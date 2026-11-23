package com.graduation.mentor.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 点评主体。
 *
 * <p>status 表达"内容审核结论"，publishedAt 表达"是否已推送给学生"，两者正交。
 */
@Data
@TableName("comment")
public class Comment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long teacherId;
    private Long studentId;
    private String term;
    private String topic;
    private String content;

    /** DRAFT / PENDING / APPROVED / RETURNED / REJECTED */
    private String status;

    private LocalDateTime submitAt;

    /** null = 通过未发布；非 null = 已发布 */
    private LocalDateTime publishedAt;

    /**
     * 最近一次撤回发布的时间。
     *
     * <p>存在的理由：撤回会把 publishedAt 置回 null，导致"从未发布"与"曾发布后撤回" 在库里完全无法区分，而前端需要据此渲染 [待发布] 与 [曾发布·已撤回]
     * 两种标签。 用时间戳而非布尔位，是因为撤回时间本身可审计。
     */
    private LocalDateTime withdrawnAt;

    /**
     * 内容版本号（每次改稿 +1）。
     *
     * <p><b>不要拿它当审核轮次</b>：旧实现把 {@code version} 写进 {@code comment_audit.round}， 但 {@code submit()} 与
     * {@code update(isSubmit)} 两条路径的递增条件不一致，导致时间线 「第 N 轮」双向出错——首次提交显示"第 2 轮"，退回重提显示"第 1 轮"。轮次现在由
     * {@code AuditEventWriter.roundOf()} 按「该点评已发生的退回事件数 + 1」推导，与本字段解耦。
     */
    private Integer version;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
