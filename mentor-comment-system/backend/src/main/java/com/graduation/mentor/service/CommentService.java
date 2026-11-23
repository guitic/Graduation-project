package com.graduation.mentor.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.graduation.mentor.common.AuditItemMapper;
import com.graduation.mentor.common.AuthContext;
import com.graduation.mentor.common.BizException;
import com.graduation.mentor.common.CommentScope;
import com.graduation.mentor.common.CommentStatus;
import com.graduation.mentor.common.PageResult;
import com.graduation.mentor.dto.CommentDtos;
import com.graduation.mentor.entity.Clazz;
import com.graduation.mentor.entity.Comment;
import com.graduation.mentor.entity.CommentAudit;
import com.graduation.mentor.entity.CommentFeedback;
import com.graduation.mentor.entity.CommentSentiment;
import com.graduation.mentor.entity.Major;
import com.graduation.mentor.entity.Student;
import com.graduation.mentor.entity.Teacher;
import com.graduation.mentor.entity.TeacherStudent;
import com.graduation.mentor.mapper.ClazzMapper;
import com.graduation.mentor.mapper.CommentAuditMapper;
import com.graduation.mentor.mapper.CommentFeedbackMapper;
import com.graduation.mentor.mapper.CommentMapper;
import com.graduation.mentor.mapper.CommentSentimentMapper;
import com.graduation.mentor.mapper.MajorMapper;
import com.graduation.mentor.mapper.StudentMapper;
import com.graduation.mentor.mapper.TeacherMapper;
import com.graduation.mentor.mapper.TeacherStudentMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 点评提交与查询服务。
 *
 * <p>权限模型：
 *
 * <ul>
 *   <li>导师：仅本人提交的点评（含草稿），且只能提交给指导关系内的学生
 *   <li>教务：全部点评
 *   <li>学生：仅本人「已发布」的点评
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentMapper commentMapper;
    private final CommentAuditMapper auditMapper;
    private final CommentSentimentMapper sentimentMapper;
    private final CommentFeedbackMapper feedbackMapper;
    private final StudentMapper studentMapper;
    private final TeacherMapper teacherMapper;
    private final ClazzMapper clazzMapper;
    private final MajorMapper majorMapper;
    private final TeacherStudentMapper teacherStudentMapper;
    private final AuthContext authContext;
    private final OperLogService operLogService;
    private final AnalysisService analysisService;
    private final AuditEventWriter eventWriter;

    // ------------------------------------------------------------------ 查询

    /** 导师端分页（本人全部） */
    public PageResult<CommentDtos.Row> pageForTeacher(CommentDtos.Query q) {
        Long teacherId = authContext.currentTeacherId();
        LambdaQueryWrapper<Comment> w = CommentScope.ownedByTeacher(teacherId);
        applyFilters(w, q);
        return page(w, q);
    }

    /** 教务端分页（全部） */
    public PageResult<CommentDtos.Row> pageForAdmin(CommentDtos.Query q) {
        if (!authContext.isAdmin()) {
            throw BizException.forbidden("仅教务管理员可查看全量点评");
        }
        LambdaQueryWrapper<Comment> w = new LambdaQueryWrapper<>();
        applyFilters(w, q);
        return page(w, q);
    }

    /** 学生端分页（仅本人已发布） */
    public PageResult<CommentDtos.Row> pageForStudent(CommentDtos.Query q) {
        Long studentId = currentStudentId();
        LambdaQueryWrapper<Comment> w = CommentScope.visibleToStudent(studentId);
        if (q.getTerm() != null && !q.getTerm().isBlank()) {
            w.eq(Comment::getTerm, q.getTerm());
        }
        w.orderByDesc(Comment::getPublishedAt);
        PageResult<CommentDtos.Row> result = page(w, q);
        // 学生端列表同样不携带「审核意见 / 情感标签」：
        // 审核意见是教务与导师的内部沟通；情感标签的对象是导师文本，展示给学生会被误读为对自己的评价。
        result.getRecords()
                .forEach(
                        r -> {
                            r.setLastOpinion(null);
                            r.setLastAuditor(null);
                            r.setSentimentLabel(null);
                            r.setLowConfidence(false);
                        });
        return result;
    }

    private void applyFilters(LambdaQueryWrapper<Comment> w, CommentDtos.Query q) {
        if (q.getStatus() != null && !q.getStatus().isBlank()) {
            if ("PUBLISHED".equals(q.getStatus())) {
                // 前端"已发布"页签：双维度合成一个筛选项
                w.eq(Comment::getStatus, CommentStatus.APPROVED).isNotNull(Comment::getPublishedAt);
            } else if ("APPROVED_UNPUBLISHED".equals(q.getStatus())) {
                w.eq(Comment::getStatus, CommentStatus.APPROVED).isNull(Comment::getPublishedAt);
            } else {
                w.eq(Comment::getStatus, q.getStatus());
            }
        }
        if (q.getTerm() != null && !q.getTerm().isBlank()) {
            w.eq(Comment::getTerm, q.getTerm());
        }
        if (q.getTeacherId() != null) {
            w.eq(Comment::getTeacherId, q.getTeacherId());
        }
        if (q.getStudentId() != null) {
            w.eq(Comment::getStudentId, q.getStudentId());
        }
        if (q.getClazzId() != null) {
            List<Long> ids =
                    studentMapper
                            .selectList(
                                    new LambdaQueryWrapper<Student>()
                                            .eq(Student::getClazzId, q.getClazzId()))
                            .stream()
                            .map(Student::getId)
                            .toList();
            if (ids.isEmpty()) {
                w.eq(Comment::getId, -1L);
            } else {
                w.in(Comment::getStudentId, ids);
            }
        }
        if (q.getKeyword() != null && !q.getKeyword().isBlank()) {
            List<Long> sids =
                    studentMapper
                            .selectList(
                                    new LambdaQueryWrapper<Student>()
                                            .like(Student::getName, q.getKeyword())
                                            .or()
                                            .like(Student::getStudentNo, q.getKeyword()))
                            .stream()
                            .map(Student::getId)
                            .toList();
            if (sids.isEmpty()) {
                w.like(Comment::getContent, q.getKeyword());
            } else {
                w.and(
                        x ->
                                x.like(Comment::getContent, q.getKeyword())
                                        .or()
                                        .in(Comment::getStudentId, sids));
            }
        }
        if (q.getStartDate() != null && !q.getStartDate().isBlank()) {
            w.ge(Comment::getCreatedAt, q.getStartDate() + " 00:00:00");
        }
        if (q.getEndDate() != null && !q.getEndDate().isBlank()) {
            w.le(Comment::getCreatedAt, q.getEndDate() + " 23:59:59");
        }
        w.orderByDesc(Comment::getUpdatedAt).orderByDesc(Comment::getId);
    }

    private PageResult<CommentDtos.Row> page(LambdaQueryWrapper<Comment> w, CommentDtos.Query q) {
        Page<Comment> p = commentMapper.selectPage(new Page<>(q.getPage(), q.getSize()), w);
        List<CommentDtos.Row> rows = toRows(p.getRecords());
        fillFeedback(rows);
        return PageResult.of(rows, p.getTotal(), q.getPage(), q.getSize());
    }

    /**
     * 批量填充「是否已反馈」。
     *
     * <p>一页 20 条不能打 20 次数据库（审查报告 P1-1 的 N+1 教训）。 未反馈的行保持 null，前端据此显示「待反馈」，与「帮助不大(0)」区分开。
     */
    private void fillFeedback(List<CommentDtos.Row> rows) {
        if (rows.isEmpty()) {
            return;
        }
        List<Long> ids = rows.stream().map(CommentDtos.Row::getId).toList();
        Map<Long, Integer> helpfulMap =
                feedbackMapper
                        .selectList(
                                new LambdaQueryWrapper<CommentFeedback>()
                                        .in(CommentFeedback::getCommentId, ids))
                        .stream()
                        .collect(
                                Collectors.toMap(
                                        CommentFeedback::getCommentId,
                                        CommentFeedback::getHelpful,
                                        (a, b) -> a));
        rows.forEach(r -> r.setFeedbackHelpful(helpfulMap.get(r.getId())));
    }

    /** 详情：按角色做数据范围校验 */
    public CommentDtos.Detail detail(Long id) {
        Comment c = commentMapper.selectById(id);
        if (c == null) {
            throw BizException.notFound("点评不存在");
        }
        assertCanView(c);

        CommentDtos.Detail d = new CommentDtos.Detail();
        d.setComment(toRows(List.of(c)).get(0));

        List<CommentAudit> audits =
                auditMapper.selectList(
                        new LambdaQueryWrapper<CommentAudit>()
                                .eq(CommentAudit::getCommentId, id)
                                .orderByAsc(CommentAudit::getAuditAt));
        // 裁剪规则只在 AuditItemMapper 一处实现（审核意见永不进学生端）
        boolean forStudent = authContext.isStudent();
        d.setAudits(audits.stream().map(a -> AuditItemMapper.of(a, forStudent)).toList());

        CommentSentiment s =
                sentimentMapper.selectOne(
                        new LambdaQueryWrapper<CommentSentiment>()
                                .eq(CommentSentiment::getCommentId, id)
                                .last("limit 1"));
        d.setSentiment(s);
        d.setFeedback(feedbackOf(id));
        return d;
    }

    // ------------------------------------------------------------------ 学生反馈

    /**
     * 提交或更新本人对某条点评的反馈。
     *
     * <p><b>为什么复用 {@link #assertCanView}</b>：反馈的可见范围与点评的可见范围必须完全一致。 学生只能对「本人 +
     * 已发布」的点评反馈——点评被撤回后，学生端看不到它， 反馈入口自然消失。若这里另写一套判断，撤回发布后就会出现「看不到点评但能提交反馈」的裂缝。
     *
     * <p><b>为什么只允许学生提交</b>：导师与教务走 assertCanView 也会被放行， 但反馈的主体是学生。不拦的话导师能给自己写的点评打「有帮助」，这条数据就失去了意义。
     *
     * <p><b>并发说明</b>：同一学生连点两次提交，极小概率同时走到 insert 并撞 {@code
     * uk_feedback_pair}。毕设场景（单人操作）不做额外重试；真出现时前端会收到一次失败提示， 重试即走更新分支。用唯一索引兜底而不是先查后插加锁，是为了不让读路径承担写锁。
     */
    @Transactional
    public void saveFeedback(Long commentId, CommentDtos.FeedbackReq req) {
        if (!authContext.isStudent()) {
            throw BizException.forbidden("只有学生可以提交点评反馈");
        }
        // 不依赖 Controller 的 @Valid：Boolean.TRUE.equals(null) 会静默当成"帮助不大"，
        // 一条本该被拒绝的空表态就变成了明确的负面反馈——这类默认值最容易埋错数据。
        if (req.getHelpful() == null) {
            throw new BizException(400, "请选择这条点评是否对你有帮助");
        }
        Comment c = commentMapper.selectById(commentId);
        if (c == null) {
            throw BizException.notFound("点评不存在");
        }
        assertCanView(c);

        CommentFeedback exist =
                feedbackMapper.selectOne(
                        new LambdaQueryWrapper<CommentFeedback>()
                                .eq(CommentFeedback::getCommentId, commentId)
                                .last("limit 1"));

        boolean helpful = Boolean.TRUE.equals(req.getHelpful());
        String content = req.getContent() == null ? null : req.getContent().trim();
        if (content != null && content.isEmpty()) {
            // 只填空格等同于没写：存 null 而不是空串，避免导出/展示时出现空白行
            content = null;
        }

        if (exist == null) {
            CommentFeedback f = new CommentFeedback();
            f.setCommentId(commentId);
            // 归属取自点评本身，不取请求参数，也不取当前登录态——避免"给别人的点评写反馈"
            f.setStudentId(c.getStudentId());
            f.setHelpful(helpful ? 1 : 0);
            f.setContent(content);
            f.setCreatedAt(LocalDateTime.now());
            feedbackMapper.insert(f);
        } else {
            // 必须用显式 set，不能用 updateById：MyBatis-Plus 默认策略会跳过 null 字段，
            // 学生把补充说明删空后，旧文本会原样留在库里——表现为"点了提交但内容没变"。
            feedbackMapper.update(
                    null,
                    new LambdaUpdateWrapper<CommentFeedback>()
                            .eq(CommentFeedback::getId, exist.getId())
                            .set(CommentFeedback::getHelpful, helpful ? 1 : 0)
                            .set(CommentFeedback::getContent, content)
                            .set(CommentFeedback::getUpdatedAt, LocalDateTime.now()));
        }
    }

    /** 某条点评的反馈；未反馈返回 null（一条点评只对应一个学生，按 commentId 查即唯一） */
    private CommentDtos.FeedbackView feedbackOf(Long commentId) {
        CommentFeedback f =
                feedbackMapper.selectOne(
                        new LambdaQueryWrapper<CommentFeedback>()
                                .eq(CommentFeedback::getCommentId, commentId)
                                .last("limit 1"));
        if (f == null) {
            return null;
        }
        CommentDtos.FeedbackView v = new CommentDtos.FeedbackView();
        v.setHelpful(f.getHelpful());
        v.setContent(f.getContent());
        v.setCreatedAt(f.getCreatedAt());
        v.setUpdatedAt(f.getUpdatedAt());
        return v;
    }

    /**
     * 数据范围校验：管理员全量 / 导师仅本人 / 学生仅本人且已发布。
     *
     * <p><b>为什么是 public</b>：这是"谁能看这条点评"的唯一实现。 {@link AuditService#audits(Long)} 也需要同一判定，若各自写一份，
     * 迟早出现"一个接口校验了、另一个忘了"——本项目已经因此出过一次越权。 新增任何"按 id 读点评"的入口，都必须先调用这里，禁止另写一套。
     */
    public void assertCanView(Comment c) {
        if (authContext.isAdmin()) {
            return;
        }
        if (authContext.isTeacher()) {
            if (!authContext.currentTeacherId().equals(c.getTeacherId())) {
                operLogService.record("VIEW_COMMENT", "COMMENT", c.getId(), "越权访问他人点评", false);
                throw BizException.forbidden("无权查看该点评");
            }
            return;
        }
        // 学生
        Long sid = currentStudentId();
        boolean published =
                CommentStatus.APPROVED.equals(c.getStatus()) && c.getPublishedAt() != null;
        if (!sid.equals(c.getStudentId()) || !published) {
            operLogService.record("VIEW_COMMENT", "COMMENT", c.getId(), "越权访问他人或未发布点评", false);
            throw BizException.forbidden("无权查看该点评");
        }
    }

    // ------------------------------------------------------------------ 写入

    @Transactional
    public Long save(CommentDtos.SaveReq req) {
        Long teacherId = authContext.currentTeacherId();
        assertGuiding(teacherId, req.getStudentId());

        Comment c = new Comment();
        c.setTeacherId(teacherId);
        c.setStudentId(req.getStudentId());
        c.setTerm(req.getTerm());
        c.setTopic(req.getTopic());
        c.setContent(req.getContent());
        c.setVersion(1);
        c.setCreatedAt(LocalDateTime.now());
        c.setUpdatedAt(LocalDateTime.now());
        if (req.isSubmit()) {
            c.setStatus(CommentStatus.PENDING);
            c.setSubmitAt(LocalDateTime.now());
        } else {
            c.setStatus(CommentStatus.DRAFT);
        }
        commentMapper.insert(c);
        if (req.isSubmit()) {
            // 提交即入审核流，必须写 comment_audit：旧实现只写 operLog，
            // 于是导师端时间线第一条是「审核通过」，看起来像没提交就进了审核。
            eventWriter.writeSubmit(c.getId(), c.getSubmitAt());
        }
        operLogService.record(
                req.isSubmit() ? "SUBMIT_COMMENT" : "SAVE_DRAFT",
                "COMMENT",
                c.getId(),
                c.getTopic());
        return c.getId();
    }

    /** 修改草稿 / 退回后修改。仅 DRAFT 与 RETURNED 可改。 */
    @Transactional
    public void update(Long id, CommentDtos.SaveReq req) {
        Long teacherId = authContext.currentTeacherId();
        Comment c = commentMapper.selectById(id);
        if (c == null) {
            throw BizException.notFound("点评不存在");
        }
        if (!teacherId.equals(c.getTeacherId())) {
            operLogService.record("UPDATE_COMMENT", "COMMENT", id, "越权修改他人点评", false);
            throw BizException.forbidden("无权修改该点评");
        }
        assertGuiding(teacherId, req.getStudentId());

        LocalDateTime now = LocalDateTime.now();
        LambdaUpdateWrapper<Comment> u =
                new LambdaUpdateWrapper<Comment>()
                        .eq(Comment::getId, id)
                        .in(Comment::getStatus, CommentStatus.DRAFT, CommentStatus.RETURNED)
                        .set(Comment::getStudentId, req.getStudentId())
                        .set(Comment::getTerm, req.getTerm())
                        .set(Comment::getTopic, req.getTopic())
                        .set(Comment::getContent, req.getContent())
                        .set(Comment::getUpdatedAt, now);
        if (req.isSubmit()) {
            u.set(Comment::getStatus, CommentStatus.PENDING)
                    .set(Comment::getSubmitAt, now)
                    .setSql("version = version + 1");
        }
        int rows = commentMapper.update(null, u);
        if (rows == 0) {
            throw BizException.conflict("当前状态不允许修改（仅草稿或退回修改状态可编辑）");
        }
        if (req.isSubmit()) {
            // 与 save()/submit() 同一条提交路径语义：改稿后重提也必须留事件。
            eventWriter.writeSubmit(id, now);
        }
        operLogService.record(
                req.isSubmit() ? "RESUBMIT_COMMENT" : "UPDATE_DRAFT", "COMMENT", id, c.getTopic());
    }

    /** 草稿直接提交 */
    @Transactional
    public void submit(Long id) {
        Long teacherId = authContext.currentTeacherId();
        Comment c = commentMapper.selectById(id);
        if (c == null) {
            throw BizException.notFound("点评不存在");
        }
        if (!teacherId.equals(c.getTeacherId())) {
            throw BizException.forbidden("无权提交该点评");
        }
        LocalDateTime now = LocalDateTime.now();
        int rows =
                commentMapper.update(
                        null,
                        new LambdaUpdateWrapper<Comment>()
                                .eq(Comment::getId, id)
                                .in(Comment::getStatus, CommentStatus.DRAFT, CommentStatus.RETURNED)
                                .set(Comment::getStatus, CommentStatus.PENDING)
                                .set(Comment::getSubmitAt, now)
                                .set(Comment::getUpdatedAt, now));
        if (rows == 0) {
            throw BizException.conflict("当前状态不允许提交（仅草稿或退回修改状态可提交）");
        }
        eventWriter.writeSubmit(id, now);
        operLogService.record("SUBMIT_COMMENT", "COMMENT", id, c.getTopic());
    }

    /** 删除：仅草稿可删 */
    @Transactional
    public void delete(Long id) {
        Long teacherId = authContext.currentTeacherId();
        Comment c = commentMapper.selectById(id);
        if (c == null) {
            throw BizException.notFound("点评不存在");
        }
        if (!teacherId.equals(c.getTeacherId())) {
            throw BizException.forbidden("无权删除该点评");
        }
        int rows =
                commentMapper.delete(
                        new LambdaQueryWrapper<Comment>()
                                .eq(Comment::getId, id)
                                .eq(Comment::getStatus, CommentStatus.DRAFT));
        if (rows == 0) {
            throw BizException.conflict("仅草稿状态可删除");
        }
        operLogService.record("DELETE_DRAFT", "COMMENT", id, c.getTopic());
    }

    /** 指导关系校验：导师只能给自己指导的学生写点评 */
    public void assertGuiding(Long teacherId, Long studentId) {
        Long cnt =
                teacherStudentMapper.selectCount(
                        new LambdaQueryWrapper<TeacherStudent>()
                                .eq(TeacherStudent::getTeacherId, teacherId)
                                .eq(TeacherStudent::getStudentId, studentId)
                                .eq(TeacherStudent::getStatus, 1));
        if (cnt == null || cnt == 0) {
            operLogService.record("SUBMIT_COMMENT", "STUDENT", studentId, "非指导关系学生，已拒绝", false);
            throw BizException.forbidden("该学生不在您的指导范围内，无法提交点评");
        }
    }

    public Long currentStudentId() {
        if (!authContext.isStudent()) {
            throw BizException.forbidden("仅学生可访问");
        }
        Student s =
                studentMapper.selectOne(
                        new LambdaQueryWrapper<Student>()
                                .eq(Student::getUserId, authContext.userId())
                                .last("limit 1"));
        if (s == null) {
            throw BizException.forbidden("当前账号未绑定学生档案");
        }
        return s.getId();
    }

    /**
     * 学生端成长画像。
     *
     * <p>数据范围严格复用 {@link CommentScope#visibleToStudent(Long)}（已发布 + 本人）， 身份由 {@link
     * #currentStudentId()} 从登录态解析，前端无法指定他人。
     *
     * <p>只产出数量 / 学期 / 主题 / 反馈四类客观数据，**不返回情感标签、词云、审核意见或任何导师评价字段** —— 这是学生端详情既有的隐私约定，画像页必须延续。
     */
    public com.graduation.mentor.dto.StatDtos.StudentDashboard studentDashboard() {
        Long studentId = currentStudentId();
        List<Comment> mine = commentMapper.selectList(CommentScope.visibleToStudent(studentId));

        com.graduation.mentor.dto.StatDtos.StudentDashboard d =
                new com.graduation.mentor.dto.StatDtos.StudentDashboard();
        com.graduation.mentor.dto.StatDtos.StudentKpi k =
                new com.graduation.mentor.dto.StatDtos.StudentKpi();
        k.setReceived(mine.size());

        // 学期分布：按学期计数，降序。term 是登记项，非隐私推断
        Map<String, Long> termMap = new HashMap<>();
        // 主题分布：topic 同理
        Map<String, Long> topicMap = new HashMap<>();
        // 导师去重
        Set<Long> teacherIds = new HashSet<>();
        for (Comment c : mine) {
            if (c.getTerm() != null && !c.getTerm().isBlank()) {
                termMap.merge(c.getTerm(), 1L, Long::sum);
            }
            if (c.getTopic() != null && !c.getTopic().isBlank()) {
                topicMap.merge(c.getTopic(), 1L, Long::sum);
            }
            if (c.getTeacherId() != null) {
                teacherIds.add(c.getTeacherId());
            }
        }
        k.setTerms(termMap.size());
        k.setTeachers(teacherIds.size());

        List<com.graduation.mentor.dto.StatDtos.TermCount> termCounts =
                termMap.entrySet().stream()
                        .sorted((a, b) -> b.getKey().compareTo(a.getKey()))
                        .map(
                                e -> {
                                    com.graduation.mentor.dto.StatDtos.TermCount t =
                                            new com.graduation.mentor.dto.StatDtos.TermCount();
                                    t.setTerm(e.getKey());
                                    t.setCount(e.getValue());
                                    return t;
                                })
                        .collect(Collectors.toList());
        List<com.graduation.mentor.dto.StatDtos.TopicCount> topicCounts =
                topicMap.entrySet().stream()
                        .sorted(
                                (a, b) -> {
                                    int cmp = b.getValue().compareTo(a.getValue());
                                    return cmp != 0 ? cmp : a.getKey().compareTo(b.getKey());
                                })
                        .map(
                                e -> {
                                    com.graduation.mentor.dto.StatDtos.TopicCount t =
                                            new com.graduation.mentor.dto.StatDtos.TopicCount();
                                    t.setTopic(e.getKey());
                                    t.setCount(e.getValue());
                                    return t;
                                })
                        .collect(Collectors.toList());
        d.setTermCounts(termCounts);
        d.setTopicCounts(topicCounts);

        // 反馈统计：只统计「当前已发布点评」上的反馈。
        // 不能直接用该生的全部反馈——点评被撤回后反馈行仍在（学生写过的表达属于会话历史，不该删），
        // 若把已撤回点评的反馈也算进来，画像会出现「已反馈 2 条 > 已收 1 条」这种自相矛盾的数字。
        Set<Long> mineIds = mine.stream().map(Comment::getId).collect(Collectors.toSet());
        List<CommentFeedback> feedbacks =
                feedbackMapper
                        .selectList(
                                new LambdaQueryWrapper<CommentFeedback>()
                                        .eq(CommentFeedback::getStudentId, studentId))
                        .stream()
                        .filter(f -> f.getCommentId() != null && mineIds.contains(f.getCommentId()))
                        .toList();
        // 已反馈的点评 id 集合。用它算「已反馈」与「待反馈」两个数字，保证
        // received = feedbackGiven + pendingFeedback 恒成立。
        Set<Long> fedBackCommentIds =
                feedbacks.stream()
                        .map(CommentFeedback::getCommentId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
        com.graduation.mentor.dto.StatDtos.FeedbackStat fs =
                new com.graduation.mentor.dto.StatDtos.FeedbackStat();
        long helpful =
                feedbacks.stream().filter(f -> Integer.valueOf(1).equals(f.getHelpful())).count();
        long notHelpful =
                feedbacks.stream().filter(f -> Integer.valueOf(0).equals(f.getHelpful())).count();
        fs.setTotal(feedbacks.size());
        fs.setHelpful(helpful);
        fs.setNotHelpful(notHelpful);
        d.setFeedbackStat(fs);
        k.setFeedbackGiven(fedBackCommentIds.size());
        // 待反馈数逐条判定「已发布且我还没反馈」，而不是拿两个总数相减：
        // 相减只在「反馈集合恰好是已发布集合的子集且一一对应」时成立，一旦有撤回就对不上。
        // Math.max(0, ...) 只能兜住负数，兜不住这种少算。
        k.setPendingFeedback(
                mine.stream().filter(c -> !fedBackCommentIds.contains(c.getId())).count());

        d.setKpi(k);
        String latest =
                mine.stream()
                        .filter(c -> c.getPublishedAt() != null)
                        .map(c -> c.getPublishedAt().toString())
                        .max(String::compareTo)
                        .orElse(null);
        d.setAsOf(latest);
        d.setScopeNote("仅统计你本人已收到的已发布点评；本页不含情感分析与导师评价，仅展示客观数量与你自己提交的反馈。");
        return d;
    }

    // ------------------------------------------------------------------ 行转换

    /**
     * 批量行转换（列表页唯一入口）。
     *
     * <p><b>为什么不是逐行查</b>：旧实现每行要查导师、学生、班级、专业、情感、最近审核共 6 次， pageSize=20 时约 120 次 SQL。其中导师/学生只靠两个
     * HashMap 缓存，而班级与专业随学生变化、 情感与审核随点评变化，命中率几乎为零——分页越深越慢，且压测时表现为"数据库 CPU 高、接口慢"。
     *
     * <p>改为按 id 集合批量取：每个维度 1 条 SQL，空集合直接跳过。分页固定 **6 条 SQL**，与页大小无关。
     */
    public List<CommentDtos.Row> toRows(List<Comment> comments) {
        if (comments == null || comments.isEmpty()) {
            return List.of();
        }
        RowContext ctx = preload(comments);
        List<CommentDtos.Row> rows = new ArrayList<>(comments.size());
        for (Comment c : comments) {
            rows.add(toRow(c, ctx));
        }
        return rows;
    }

    /** 一次性把一页数据依赖的关联对象取全 */
    private RowContext preload(List<Comment> comments) {
        RowContext ctx = new RowContext();
        Set<Long> teacherIds = new HashSet<>();
        Set<Long> studentIds = new HashSet<>();
        List<Long> commentIds = new ArrayList<>(comments.size());
        for (Comment c : comments) {
            if (c.getTeacherId() != null) {
                teacherIds.add(c.getTeacherId());
            }
            if (c.getStudentId() != null) {
                studentIds.add(c.getStudentId());
            }
            commentIds.add(c.getId());
        }

        if (!teacherIds.isEmpty()) {
            for (Teacher t : teacherMapper.selectBatchIds(teacherIds)) {
                ctx.teacherNames.put(t.getId(), t.getName());
            }
        }
        if (!studentIds.isEmpty()) {
            for (Student s : studentMapper.selectBatchIds(studentIds)) {
                ctx.students.put(s.getId(), s);
            }
        }
        Set<Long> clazzIds = new HashSet<>();
        for (Student s : ctx.students.values()) {
            if (s.getClazzId() != null) {
                clazzIds.add(s.getClazzId());
            }
        }
        if (!clazzIds.isEmpty()) {
            for (Clazz cl : clazzMapper.selectBatchIds(clazzIds)) {
                ctx.clazzes.put(cl.getId(), cl);
            }
        }
        Set<Long> majorIds = new HashSet<>();
        for (Clazz cl : ctx.clazzes.values()) {
            if (cl.getMajorId() != null) {
                majorIds.add(cl.getMajorId());
            }
        }
        if (!majorIds.isEmpty()) {
            for (Major m : majorMapper.selectBatchIds(majorIds)) {
                ctx.majors.put(m.getId(), m);
            }
        }

        // 情感结果按 id 升序覆盖：同一点评若存在历史多行，取最新一条（与 limit 1 语义一致）
        for (CommentSentiment se :
                sentimentMapper.selectList(
                        new LambdaQueryWrapper<CommentSentiment>()
                                .in(CommentSentiment::getCommentId, commentIds)
                                .orderByAsc(CommentSentiment::getId))) {
            ctx.sentiments.put(se.getCommentId(), se);
        }
        // 最近一条审核事件：按时间倒序，putIfAbsent 保留首条
        for (CommentAudit a :
                auditMapper.selectList(
                        new LambdaQueryWrapper<CommentAudit>()
                                .in(CommentAudit::getCommentId, commentIds)
                                .orderByDesc(CommentAudit::getAuditAt)
                                .orderByDesc(CommentAudit::getId))) {
            ctx.lastAudits.putIfAbsent(a.getCommentId(), a);
        }
        return ctx;
    }

    public CommentDtos.Row toRow(Comment c, RowContext ctx) {
        CommentDtos.Row r = new CommentDtos.Row();
        r.setId(c.getId());
        r.setTeacherId(c.getTeacherId());
        String tName = ctx.teacherNames.get(c.getTeacherId());
        r.setTeacherName(tName == null ? "未知导师" : tName);

        Student s = ctx.students.get(c.getStudentId());
        if (s != null) {
            r.setStudentId(s.getId());
            r.setStudentName(s.getName());
            r.setStudentNo(s.getStudentNo());
            Clazz cl = ctx.clazzes.get(s.getClazzId());
            if (cl != null) {
                r.setClazzName(cl.getName());
                Major m = ctx.majors.get(cl.getMajorId());
                r.setMajorName(m == null ? null : m.getName());
            }
        }
        r.setTerm(c.getTerm());
        r.setTopic(c.getTopic());
        r.setContent(c.getContent());
        r.setStatus(c.getStatus());
        r.setStatusLabel(CommentStatus.label(c.getStatus()));
        r.setPublished(c.getPublishedAt() != null);
        r.setPublishedAt(c.getPublishedAt());
        r.setWithdrawnAt(c.getWithdrawnAt());
        r.setEverWithdrawn(c.getWithdrawnAt() != null);
        r.setSubmitAt(c.getSubmitAt());
        r.setCreatedAt(c.getCreatedAt());
        r.setUpdatedAt(c.getUpdatedAt());
        r.setVersion(c.getVersion());

        CommentSentiment se = ctx.sentiments.get(c.getId());
        if (se != null) {
            r.setSentimentLabel(se.getLabel());
            r.setLowConfidence(se.getLowConfidence() != null && se.getLowConfidence() == 1);
        }

        CommentAudit last = ctx.lastAudits.get(c.getId());
        if (last != null) {
            r.setLastOpinion(authContext.isStudent() ? null : last.getOpinion());
            r.setLastAuditAt(last.getAuditAt());
            r.setLastAuditor(last.getAuditorName());
        }
        return r;
    }

    /** 一页数据的关联对象快照：把 N+1 压成固定条数的 SQL */
    public static final class RowContext {

        private final Map<Long, String> teacherNames = new HashMap<>();
        private final Map<Long, Student> students = new HashMap<>();
        private final Map<Long, Clazz> clazzes = new HashMap<>();
        private final Map<Long, Major> majors = new HashMap<>();
        private final Map<Long, CommentSentiment> sentiments = new HashMap<>();
        private final Map<Long, CommentAudit> lastAudits = new HashMap<>();
    }
}
