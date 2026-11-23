package com.graduation.mentor.controller;

import com.graduation.mentor.common.PageResult;
import com.graduation.mentor.common.R;
import com.graduation.mentor.dto.CommentDtos;
import com.graduation.mentor.mapper.CommentMapper;
import com.graduation.mentor.service.CommentService;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生端接口。
 *
 * <p><b>设计约束（重要）</b>：学生端详情只返回 <b>正文 / 导师姓名 / 发布时间</b> 三个字段。
 *
 * <ul>
 *   <li>不返回审核意见 —— 审核意见是教务与导师之间的内部沟通，给学生看会引发误解与冲突；
 *   <li>不返回情感倾向标签 —— 情感分析的对象是"导师写的文本"，不是"对学生的评价"。 若把标签展示给学生，会被误读为导师对自己有负面评价，属语义错位。
 * </ul>
 *
 * 这两个字段在 DTO 层就不存在，而不是"查出来前端不显示"。
 */
@RestController
@RequestMapping("/api/student-comment")
@RequiredArgsConstructor
public class StudentController {

    private final CommentService commentService;
    private final CommentMapper commentMapper;

    @GetMapping("/page")
    public R<PageResult<CommentDtos.Row>> page(CommentDtos.Query q) {
        return R.ok(commentService.pageForStudent(q));
    }

    /**
     * 学生成长画像：只含数量 / 学期 / 主题 / 本人反馈四类客观数据。
     *
     * <p>刻意不提供情感与词云——学生端详情既有约定就是不展示针对点评文本的分析标签。 身份由服务端从登录态解析，前端无法查看他人。
     */
    @GetMapping("/dashboard")
    public R<com.graduation.mentor.dto.StatDtos.StudentDashboard> dashboard() {
        return R.ok(commentService.studentDashboard());
    }

    /** 学生详情：只有正文、导师姓名、发布时间，外加本人写过的反馈 */
    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        CommentDtos.Detail d = commentService.detail(id);
        CommentDtos.Row c = d.getComment();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", c.getId());
        out.put("content", c.getContent());
        out.put("teacherName", c.getTeacherName());
        out.put("publishedAt", c.getPublishedAt());
        out.put("term", c.getTerm());
        out.put("topic", c.getTopic());
        // 只回传「本人写过的反馈」，不是"该点评收到的反馈"。
        // 一条点评只对应一个学生，两者恰好等价；但按后者理解会给未来"多条反馈"埋下越权伏笔。
        out.put("myFeedback", d.getFeedback());
        return R.ok(out);
    }

    /**
     * 提交 / 更新本人对某条已发布点评的反馈。
     *
     * <p>反馈对象是「这条点评对我的帮助」，不是「对导师的评价」：不进情感统计、不改点评状态、 不构成评分。数据范围校验复用 {@code
     * assertCanView}——点评被撤回后此处自动 403。
     */
    @PostMapping("/{id}/feedback")
    public R<Void> feedback(
            @PathVariable Long id, @Valid @RequestBody CommentDtos.FeedbackReq req) {
        commentService.saveFeedback(id, req);
        return R.ok();
    }
}
