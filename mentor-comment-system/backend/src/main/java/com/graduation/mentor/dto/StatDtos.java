package com.graduation.mentor.dto;

import java.util.List;
import java.util.Map;
import lombok.Data;

/** 统计报表 DTO */
public class StatDtos {

    /** 统计筛选条件（与点评列表共用一套维度） */
    @Data
    public static class Scope {
        private String term;
        private Long teacherId;
        private Long clazzId;
        private Long studentId;
        private String startDate;
        private String endDate;

        /** 趋势图回溯月数，默认 6 */
        private int months = 6;
    }

    /** 概览卡片 */
    @Data
    public static class Kpi {
        private long total;
        private long published;
        private long pending;
        private long unpublished;
        private long returned;
        private long rejected;
        private long draft;
        private long lowConfidence;

        /** 平均审核时长（小时），无样本时为 null */
        private Double avgAuditHours;
    }

    /** 情感分布（受 n>=5 门槛约束） */
    @Data
    public static class SentimentDist {
        private long total;
        private long positive;
        private long neutral;
        private long negative;

        /** 占比：样本不足时一律为 null，前端拿不到数，避免"藏起来但接口给了" */
        private Double positiveRate;

        private Double neutralRate;
        private Double negativeRate;

        /** 是否达到最小样本量 */
        private boolean enough;

        private int minSample;
    }

    /** 趋势图 */
    @Data
    public static class Trend {
        /** 月份标签，如 2026-05 */
        private List<String> months;

        /** 各情感的数量序列（永远可画） */
        private List<Long> positiveCount;

        private List<Long> neutralCount;
        private List<Long> negativeCount;

        /** 比率序列。稀疏桶为 null（前端断线）， 整图样本 <5 时整条为 null（前端不画比率线）。 */
        private List<Double> positiveRate;

        /** 每个桶的样本量，前端做浅色处理 */
        private List<Long> bucketTotal;

        private boolean rateAvailable;
        private int minSample;

        /** 当前未完结月份（最后一个桶）。前端据此把该段渲染成虚线/斜纹， 表达"当月持续更新中"。生产环境每月都会触发，演示种子不放当月数据。 */
        private String inProgressMonth;

        /** 每个桶是否属于当前未完结月 */
        private List<Boolean> inProgress;
    }

    /** 审核状态统计 */
    @Data
    public static class AuditStat {
        private long draft;
        private long pending;
        private long approved;
        private long unpublished;
        private long returned;
        private long rejected;
        private long total;
    }

    /** 词云项 */
    @Data
    public static class WordItem {
        private String name;
        private long value;

        public WordItem(String name, long value) {
            this.name = name;
            this.value = value;
        }
    }

    /** 词云结果（受 n>=3 门槛约束） */
    @Data
    public static class WordCloud {
        private long sampleCount;
        private boolean enough;
        private int minSample;
        private List<WordItem> words;
    }

    /** 词云词条下钻明细 */
    @Data
    public static class WordDetail {
        private String word;
        private long sampleCount;
        private boolean allowed;
        private int minSample;
        private List<Map<String, Object>> comments;
    }

    /** 趋势点下钻（门禁按桶级样本量） */
    @Data
    public static class TrendPointDetail {
        private String month;
        private long sampleCount;
        private boolean allowed;
        private int minSample;
        private List<Map<String, Object>> comments;
    }

    /** Dashboard 聚合返回 */
    @Data
    public static class Dashboard {
        private Kpi kpi;
        private SentimentDist sentiment;
        private Trend trend;
        private AuditStat auditStat;
        private WordCloud wordCloud;
        private String methodVersion;
        private String scopeNote;

        /** 统计截至：已发布点评中最大的 published_at。由数据自证窗口，不靠人记 */
        private String asOf;
    }

    /**
     * KPI 卡下钻明细（点卡片看这批点评）。
     *
     * <p>label / caliber 由后端下发而不是前端硬编码：口径说明与查询条件是同一处代码产出的， 改了口径不会出现"文案说全量、SQL 却带筛选"的错位。
     */
    @Data
    public static class KpiDetail {
        /**
         * 指标 key：total / published / pending / unpublished / returned / rejected / lowConfidence
         */
        private String kpi;

        private String label;

        /** 口径说明：这批数据是否受学期/导师/班级筛选影响 */
        private String caliber;

        private long total;
        private long page;
        private long size;

        /** 明细行：与点评列表同一个 Row，字段完全一致 */
        private List<CommentDtos.Row> records;
    }

    /**
     * 导师端个人画像。
     *
     * <p><b>刻意不含 {@link AuditStat}</b>：审核队列长度、退回率是教务的管理指标， 给导师看等于把全院的流程压力摊到个人身上，且这些数字与"我的指导质量"无关。
     * 同理不含"待发布数"——那是教务的待办。
     *
     * <p>KPI 也重新算：{@link Dashboard#getKpi()} 里的草稿/待审核是**全量**口径， 直接复用会让导师看到全院的草稿数，属于越权披露。
     */
    @Data
    public static class MyDashboard {
        private Kpi kpi;
        private SentimentDist sentiment;
        private Trend trend;
        private WordCloud wordCloud;
        private String methodVersion;
        private String scopeNote;
        private String asOf;
    }

    /**
     * 学生端成长画像。
     *
     * <p><b>刻意不含情感分布、词云、审核意见、任何导师评价字段</b>：学生端详情的隐私约定是"不展示针对文本的分析标签"，
     * 这些标签的对象是导师写的文本，给学生看会被误读为"导师对我的负面评价"。因此这里只提供三类数据：
     *
     * <ol>
     *   <li>数量类（收到点评数 / 学期数 / 导师数 / 反馈数）——绝对条数不涉隐私；
     *   <li>主题与学期的分布（点评的 topic / term 字段，均为客观登记项）；
     *   <li>学生自己提交的反馈统计——数据主体就是本人。
     * </ol>
     */
    @Data
    public static class StudentDashboard {
        private StudentKpi kpi;
        private List<TermCount> termCounts;
        private List<TopicCount> topicCounts;
        private FeedbackStat feedbackStat;
        private String scopeNote;
        private String asOf;
    }

    @Data
    public static class StudentKpi {
        /** 本人收到的已发布点评数 */
        private long received;

        /** 覆盖学期数 */
        private long terms;

        /** 指导过本人的导师数 */
        private long teachers;

        /** 已提交反馈数 */
        private long feedbackGiven;

        /** 已发布但尚未反馈的点评数 */
        private long pendingFeedback;
    }

    @Data
    public static class TermCount {
        private String term;
        private long count;
    }

    @Data
    public static class TopicCount {
        private String topic;
        private long count;
    }

    @Data
    public static class FeedbackStat {
        /** 已反馈总数 */
        private long total;

        /** 有帮助 */
        private long helpful;

        /** 帮助不大 */
        private long notHelpful;
    }

    /**
     * 点评覆盖率。
     *
     * <p>回答的是「该发生而没发生的点评」——系统原来只管已经写了的，教务要催覆盖率只能线下问。
     */
    @Data
    public static class Coverage {
        /** 统计学期；null 表示不限学期（全部） */
        private String term;

        /** 口径说明，前端直接展示，避免"覆盖率 80%"被误读成"80% 的学生被写了" */
        private String scopeNote;

        private long totalShould;

        private long totalDone;

        private long totalMissing;

        /** 总覆盖率 0~1；分母为 0 时为 null（前端显示「—」而不是 0%） */
        private Double rate;

        private List<CoverageRow> rows;
    }

    @Data
    public static class CoverageRow {
        private Long teacherId;
        private String teacherName;
        private String teacherNo;

        /**
         * 导师档案状态：1 在用 / 0 已停用。
         *
         * <p>停用导师**仍然进表**：他名下若还有未解绑的学生，这些学生同样需要有人写点评。 过滤掉他们会让人凭空消失——教务看不到、也就不会去处理。
         */
        private Integer teacherStatus;

        /** 分母：当前活跃指导关系数 */
        private long should;

        /** 分子：已提交及以上（含待审核）的点评，按学生去重 */
        private long done;

        private long missing;

        /** 0~1；should 为 0 时不会出现在列表里 */
        private Double rate;

        /** 还没写点评的学生姓名，用于「去催」 */
        private List<String> missingStudents;
    }
}
