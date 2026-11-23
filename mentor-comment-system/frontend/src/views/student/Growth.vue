<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">成长画像</div>
        <div class="mc-page-sub">你在校期间收到的点评概览与自己的反馈参与情况</div>
      </div>
      <span v-if="dash?.asOf" class="mc-muted asof">截至 {{ fmtDate(dash.asOf) }}</span>
    </div>

    <!-- KPI -->
    <KpiGrid :kpis="kpis" :columns="5" />

    <div class="growth-grid">
      <!-- 学期分布 -->
      <div class="mc-card panel">
        <div class="sec-title">点评学期分布</div>
        <div v-if="dash?.termCounts?.length" class="bars">
          <div v-for="t in dash.termCounts" :key="t.term" class="bar-row">
            <span class="bar-label">{{ t.term }}</span>
            <div class="bar-track"><i :style="{ width: barPct(t.count, maxTerm) + '%' }" /></div>
            <span class="bar-value mc-mono">{{ t.count }}</span>
          </div>
        </div>
        <div v-else class="mini-empty">暂无数据</div>
      </div>

      <!-- 主题分布 -->
      <div class="mc-card panel">
        <div class="sec-title">指导主题分布</div>
        <div v-if="dash?.topicCounts?.length" class="bars">
          <div v-for="t in dash.topicCounts" :key="t.topic" class="bar-row">
            <span class="bar-label" :title="t.topic">{{ t.topic }}</span>
            <div class="bar-track"><i :style="{ width: barPct(t.count, maxTopic) + '%' }" /></div>
            <span class="bar-value mc-mono">{{ t.count }}</span>
          </div>
        </div>
        <div v-else class="mini-empty">暂无数据</div>
      </div>
    </div>

    <!-- 反馈参与 -->
    <div class="mc-card feedback-panel">
      <div class="sec-title">我的反馈参与</div>
      <div class="fb-grid">
        <div class="fb-num">
          <b class="mc-mono">{{ dash?.feedbackStat?.total ?? 0 }}</b>
          <span>已反馈</span>
        </div>
        <div class="fb-num ok">
          <b class="mc-mono">{{ dash?.feedbackStat?.helpful ?? 0 }}</b>
          <span>觉得有帮助</span>
        </div>
        <div class="fb-num muted">
          <b class="mc-mono">{{ dash?.feedbackStat?.notHelpful ?? 0 }}</b>
          <span>帮助不大</span>
        </div>
        <div class="fb-num warn">
          <b class="mc-mono">{{ dash?.kpi?.pendingFeedback ?? 0 }}</b>
          <span>待反馈</span>
        </div>
      </div>
      <div v-if="(dash?.kpi?.pendingFeedback ?? 0) > 0" class="fb-cta">
        <el-button type="primary" plain :icon="EditPen" @click="$router.push('/todo-feedback')">
          去反馈待处理的点评
        </el-button>
      </div>
    </div>

    <div class="mc-card note-card">
      <div class="sec-title">关于本页</div>
      <p>{{ dash?.scopeNote || '仅统计你本人已收到的已发布点评。' }}</p>
      <p class="mc-muted">
        这里展示的是客观数量与你自己提交的反馈，不包含情感分析，也不构成任何对你的评价。
      </p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { EditPen } from '@element-plus/icons-vue'
import KpiGrid from '../../components/dashboard/KpiGrid.vue'
import { studentDashboard } from '../../api/comment'
import { fmtDate } from '../../utils/status'

const loading = ref(false)
const dash = ref(null)

const kpis = computed(() => {
  const k = dash.value?.kpi || {}
  return [
    {
      key: 'received',
      label: '收到点评',
      value: k.received ?? 0,
      foot: '已发布的点评',
      tone: 'ok'
    },
    { key: 'terms', label: '覆盖学期', value: k.terms ?? 0, foot: '横跨的学期数', tone: '' },
    { key: 'teachers', label: '指导导师', value: k.teachers ?? 0, foot: '为你写过点评', tone: '' },
    {
      key: 'feedback',
      label: '已反馈',
      value: k.feedbackGiven ?? 0,
      foot: '你提交过反馈',
      tone: 'info'
    },
    {
      key: 'pending',
      label: '待反馈',
      value: k.pendingFeedback ?? 0,
      foot: '尚未给出反馈',
      tone: 'warn'
    }
  ]
})

const maxTerm = computed(() => Math.max(1, ...(dash.value?.termCounts || []).map((t) => t.count)))
const maxTopic = computed(() => Math.max(1, ...(dash.value?.topicCounts || []).map((t) => t.count)))

function barPct(v, max) {
  return Math.round((v / max) * 100)
}

async function load() {
  loading.value = true
  try {
    dash.value = await studentDashboard()
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.asof {
  font-size: 12px;
}
.growth-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}
.panel {
  padding: 18px;
}
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
  margin-bottom: 16px;
}
.bars {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.bar-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.bar-label {
  width: 92px;
  font-size: 12px;
  color: var(--mc-text-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex-shrink: 0;
}
.bar-track {
  flex: 1;
  height: 10px;
  background: var(--mc-surface-3);
  border-radius: var(--mc-radius-sm);
  overflow: hidden;
}
.bar-track i {
  display: block;
  height: 100%;
  background: var(--mc-primary);
  border-radius: var(--mc-radius-sm);
  opacity: 0.85;
}
.bar-value {
  width: 30px;
  text-align: right;
  font-size: 13px;
  color: var(--mc-text-1);
}
.feedback-panel {
  padding: 18px;
  margin-bottom: 16px;
}
.fb-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}
.fb-num {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 16px;
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius-sm);
}
.fb-num b {
  font-size: 24px;
  color: var(--mc-text-1);
}
.fb-num.ok b {
  color: var(--st-published-fg);
}
.fb-num.warn b {
  color: var(--st-pending-fg);
}
.fb-num.muted b {
  color: var(--mc-text-3);
}
.fb-num span {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 6px;
}
.fb-cta {
  margin-top: 16px;
  text-align: center;
}
.note-card {
  padding: 18px;
}
.note-card p {
  font-size: 12px;
  line-height: 1.8;
  color: var(--mc-text-2);
  margin: 0 0 6px;
}
.mini-empty {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-3);
  font-size: 13px;
}
@media (max-width: 1100px) {
  .growth-grid {
    grid-template-columns: 1fr;
  }
  .fb-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
