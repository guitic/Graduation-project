package com.graduation.mentor.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.graduation.mentor.common.AuthContext;
import com.graduation.mentor.common.CommentStatus;
import com.graduation.mentor.entity.CommentAudit;
import com.graduation.mentor.mapper.CommentAuditMapper;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * {@code comment_audit} 事件的**唯一写入口**。
 *
 * <p><b>为什么单独抽出来（这条注释是给未来的你留的）</b>：提交事件（{@code SUBMIT}）原本没有任何一条 生产路径写入——{@code
 * AuditService.writeEvent} 的 5 个调用点全是教务动作，只有种子数据 {@code DemoDataInitializer} 手工补了 SUBMIT
 * 行。结果是导师点开自己的点评，时间线第一条是 「审核通过」或「退回修改」，前面没有「提交审核」，看起来像没提交就进了审核。
 *
 * <p>把写入补到 {@code CommentService} 时会撞上依赖方向问题：{@code AuditService} 已经注入了 {@code CommentService}（它要用
 * {@code assertCanView} 做数据范围校验），反向注入就成环，而 Spring Boot 3.2.5 默认 {@code
 * allow-circular-references=false}——不是警告，是**启动直接失败**。 所以事件装配逻辑放在这个不依赖任何 Service 的组件里，两边都注入它，环就断了。
 *
 * <p><b>不要绕过它直接 {@code auditMapper.insert(...)}</b>：{@code auditorId / auditorName / round}
 * 的装配规则只能有一份。这类"两份实现"的事故在本项目已经发生过一次（见 {@link com.graduation.mentor.common.AuditItemMapper} 的类注释）。
 */
@Component
@RequiredArgsConstructor
public class AuditEventWriter {

    /** 事件类型：退回修改。轮次推导依赖它，故在此冗余一份常量引用。 */
    private static final String ACT_RETURN = AuditService.ACT_RETURN;

    private final CommentAuditMapper auditMapper;
    private final AuthContext authContext;

    /**
     * 写入一条事件，轮次由 {@link #roundOf(Long)} 现场推导。
     *
     * <p>签名里没有 {@code round} 参数是刻意的：轮次不是调用方该决定的事。旧实现让每个调用点传 {@code c.getVersion()}，而 {@code
     * version} 在两条提交路径上的递增规则不一致，导致"第 N 轮" 双向出错——首次提交显示"第 2 轮"，退回重提显示"第 1 轮"。
     */
    public void write(
            Long commentId,
            String result,
            String actionType,
            String opinion,
            String beforeContent,
            LocalDateTime at) {
        CommentAudit a = new CommentAudit();
        a.setCommentId(commentId);
        a.setAuditorId(authContext.userId());
        a.setAuditorName(authContext.currentUser().getRealName());
        a.setResult(result);
        a.setActionType(actionType);
        a.setOpinion(opinion);
        a.setBeforeContent(beforeContent);
        a.setRound(roundOf(commentId));
        a.setAuditAt(at == null ? LocalDateTime.now() : at);
        auditMapper.insert(a);
    }

    /**
     * 写一条「提交审核」事件。
     *
     * <p>三条提交路径（新建即提交 / 改稿后重提 / 草稿直接提交）共用这一个入口：提交事件的形态
     * （result、actionType、是否有意见与快照）只在这里定义一次，避免三处各写一遍后漂移。
     */
    public void writeSubmit(Long commentId, LocalDateTime at) {
        write(commentId, CommentStatus.PENDING, AuditService.ACT_SUBMIT, null, null, at);
    }

    /**
     * 轮次 = 该点评已发生的「退回」次数 + 1。
     *
     * <p>必须**在写本次事件之前**调用，否则「退回」事件会把自己算进去：
     *
     * <ul>
     *   <li>首次提交：已退回 0 次 → 第 1 轮
     *   <li>被退回：已退回 0 次 → 第 1 轮（这是第 1 次退回）
     *   <li>重新提交：已退回 1 次 → 第 2 轮
     *   <li>审核通过：已退回 1 次 → 第 2 轮
     * </ul>
     *
     * <p>与 {@code comment.version} 完全解耦。{@code version} 在 {@code submit()} 与 {@code
     * update(isSubmit)} 两条路径上的递增条件不同，拿它当轮次必然出错；按事件表推导则 与"实际发生过什么"一致，历史数据也自动正确。
     */
    public int roundOf(Long commentId) {
        Long returns =
                auditMapper.selectCount(
                        new LambdaQueryWrapper<CommentAudit>()
                                .eq(CommentAudit::getCommentId, commentId)
                                .eq(CommentAudit::getActionType, ACT_RETURN));
        return returns == null ? 1 : returns.intValue() + 1;
    }
}
