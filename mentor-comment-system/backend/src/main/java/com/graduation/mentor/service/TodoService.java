package com.graduation.mentor.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.graduation.mentor.common.AuthContext;
import com.graduation.mentor.common.CommentScope;
import com.graduation.mentor.common.CommentStatus;
import com.graduation.mentor.entity.Comment;
import com.graduation.mentor.entity.CommentFeedback;
import com.graduation.mentor.mapper.CommentFeedbackMapper;
import com.graduation.mentor.mapper.CommentMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 待办计数。
 *
 * <p><b>为什么要有这个端点</b>：侧边栏角标原来只给教务（{@code refreshPending()} 第一行就是 {@code if (!isAdmin)
 * return}），导师的「退回修改」、学生的「待反馈」都是明确待办却在界面上毫无提示。 结果是"打开系统不知道该干什么"，只能挨个页面点开看。
 *
 * <p><b>为什么是派生计数而不是一张通知表</b>：通知表在 demo 模式下（H2 内存库，重启即重置） 天然失去演示价值，而且需要"已读/未读"状态才能用——那又是一张表和一堆一致性问题。
 * 这些数字全部从业务表实时推导，重启不影响，且天然与列表条数恒等。
 *
 * <p>一次返回全部角色的键，未涉及的置 0：前端按 badgeKey 取值，不必按角色写三套逻辑。
 */
@Service
@RequiredArgsConstructor
public class TodoService {

    private final CommentMapper commentMapper;
    private final CommentFeedbackMapper feedbackMapper;
    private final CommentService commentService;
    private final AuthContext authContext;

    /** 当前登录人的待办数 */
    public Map<String, Long> counts() {
        Map<String, Long> out = new LinkedHashMap<>();
        out.put("pending", 0L);
        out.put("unpublished", 0L);
        out.put("returned", 0L);
        out.put("draft", 0L);
        out.put("pendingFeedback", 0L);

        if (authContext.isAdmin()) {
            out.put("pending", commentMapper.selectCount(byStatus(CommentStatus.PENDING)));
            out.put("unpublished", commentMapper.selectCount(CommentScope.approvedNotPublished()));
            return out;
        }
        if (authContext.isTeacher()) {
            Long teacherId = authContext.currentTeacherId();
            out.put("returned", countByTeacher(teacherId, CommentStatus.RETURNED));
            out.put("draft", countByTeacher(teacherId, CommentStatus.DRAFT));
            out.put("pendingFeedback", pendingFeedbackForTeacher(teacherId));
            return out;
        }
        if (authContext.isStudent()) {
            out.put(
                    "pendingFeedback",
                    pendingFeedbackForStudent(commentService.currentStudentId()));
        }
        return out;
    }

    private LambdaQueryWrapper<Comment> byStatus(String status) {
        return new LambdaQueryWrapper<Comment>().eq(Comment::getStatus, status);
    }

    private long countByTeacher(Long teacherId, String status) {
        Long n = commentMapper.selectCount(byStatus(status).eq(Comment::getTeacherId, teacherId));
        return n == null ? 0 : n;
    }

    /** 导师名下「已发布但学生还没反馈」的条数 —— 反馈中心的待办 */
    private long pendingFeedbackForTeacher(Long teacherId) {
        List<Comment> published =
                commentMapper.selectList(
                        CommentScope.published().eq(Comment::getTeacherId, teacherId));
        if (published.isEmpty()) {
            return 0;
        }
        List<Long> ids = published.stream().map(Comment::getId).toList();
        Long fed =
                feedbackMapper.selectCount(
                        new LambdaQueryWrapper<CommentFeedback>()
                                .in(CommentFeedback::getCommentId, ids));
        return Math.max(0, ids.size() - (fed == null ? 0 : fed));
    }

    /**
     * 学生「已发布且我还没反馈」的条数。
     *
     * <p>口径必须按 id 交集算，不能拿「已发布总数 - 反馈总数」相减：点评被撤回后反馈行仍在 （学生写过的表达属于会话历史，不该删），相减会少算，而 {@code
     * Math.max(0, ...)} 只兜负数。 这与 {@code CommentService.studentDashboard()} 里的算法保持一致，两处数字必须相等。
     */
    private long pendingFeedbackForStudent(Long studentId) {
        List<Comment> mine = commentMapper.selectList(CommentScope.visibleToStudent(studentId));
        if (mine.isEmpty()) {
            return 0;
        }
        Set<Long> mineIds = mine.stream().map(Comment::getId).collect(Collectors.toSet());
        Set<Long> fedIds =
                feedbackMapper
                        .selectList(
                                new LambdaQueryWrapper<CommentFeedback>()
                                        .eq(CommentFeedback::getStudentId, studentId))
                        .stream()
                        .map(CommentFeedback::getCommentId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet());
        return mineIds.stream().filter(id -> !fedIds.contains(id)).count();
    }
}
