<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">趋势与词云</div>
        <div class="mc-page-sub">
          从时间与文本两个维度观察点评：发布趋势与高频词。点击月份或词语可下钻到点评明细
        </div>
      </div>
      <div class="head-actions">
        <el-select v-model="filters.months" class="f-months" @change="reload">
          <el-option :value="3" label="近 3 个月" />
          <el-option :value="6" label="近 6 个月" />
          <el-option :value="12" label="近 12 个月" />
        </el-select>
      </div>
    </div>

    <div class="mc-card filter-bar">
      <el-select
        v-model="filters.term"
        placeholder="全部学期"
        clearable
        class="f-item"
        @change="reload"
      >
        <el-option v-for="t in options.terms" :key="t" :label="t" :value="t" />
      </el-select>
      <el-select
        v-model="filters.teacherId"
        placeholder="全部导师"
        clearable
        filterable
        class="f-item"
        @change="reload"
      >
        <el-option v-for="t in options.teachers" :key="t.id" :label="t.name" :value="t.id" />
      </el-select>
      <el-button text :icon="RefreshLeft" @click="resetFilters">重置</el-button>
    </div>

    <div class="chart-grid">
      <TrendCard :data="dash?.trend" :min-sample="minSample" @drill="openTrendDrill" />
      <WordCloudCard :data="dash?.wordCloud" :min-sample="minSample" @drill="openWordDrill" />
    </div>

    <div class="mc-card note-card">
      <div class="sec-title">口径说明</div>
      <ul>
        <li>趋势按发布月份归集，<b>当月为未完结月</b>（柱体斜纹），不应据其低值判断为下降。</li>
        <li>正向率折线在整图样本不足时不绘制；词云样本低于门槛时不展示。</li>
        <li>高频词已过滤停用词与姓名学号，词的大小表示频次、不代表情感倾向。</li>
      </ul>
    </div>

    <!-- 下钻抽屉 -->
    <el-drawer v-model="drillVisible" size="600px" :with-header="false" destroy-on-close>
      <div class="drill">
        <div class="drill-title">{{ drillTitle }}</div>
        <div class="drill-sub mc-muted">{{ drillSub }}</div>
        <div v-loading="drillLoading">
          <div v-if="drillBlocked" class="mc-card gate-hint">
            <el-icon><Lock /></el-icon>
            <div>该范围样本量低于门槛（{{ drillMinSample }} 条），出于隐私考虑不展示明细。</div>
          </div>
          <div v-for="r in drillRows" :key="r.id" class="drill-item">
            <div class="di-head">
              <b>{{ r.topic || '点评' }}</b>
              <SentimentTag :label="r.sentimentLabel" :low-confidence="r.lowConfidence" />
            </div>
            <div class="di-meta mc-muted">
              {{ r.studentName }} · {{ r.teacherName }} · {{ r.term }}
            </div>
            <div class="di-content">{{ r.content }}</div>
          </div>
          <div v-if="!drillRows.length && !drillLoading && !drillBlocked" class="mini-empty">
            该范围暂无可展示的明细
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { RefreshLeft, Lock } from '@element-plus/icons-vue'
import TrendCard from '../../components/dashboard/TrendCard.vue'
import WordCloudCard from '../../components/dashboard/WordCloudCard.vue'
import SentimentTag from '../../components/SentimentTag.vue'
import { dashboard, trendPoint, wordDetail } from '../../api/report'
import { terms, teachers } from '../../api/person'
import { limits } from '../../utils/limits'

const loading = ref(false)
const dash = ref(null)
const filters = reactive({ term: '', teacherId: null, months: 6 })
const options = reactive({ terms: [], teachers: [] })
const minSample = computed(() => dash.value?.sentiment?.minSample ?? limits.minSample)

const drillVisible = ref(false)
const drillLoading = ref(false)
const drillTitle = ref('')
const drillRows = ref([])
const drillTotal = ref(0)
const drillBlocked = ref(false)
const drillMinSample = ref(5)
const drillSub = computed(() =>
  drillBlocked.value ? '样本门槛未达标' : `共 ${drillTotal.value} 条点评（受样本门槛约束）`
)

function scopeParams() {
  const p = { months: filters.months }
  if (filters.term) p.term = filters.term
  if (filters.teacherId) p.teacherId = filters.teacherId
  return p
}

async function reload() {
  loading.value = true
  try {
    dash.value = await dashboard(scopeParams())
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.term = ''
  filters.teacherId = null
  filters.months = 6
  reload()
}

async function openTrendDrill(payload) {
  // TrendCard 可能回传月份字符串或 { month }
  const month = typeof payload === 'string' ? payload : payload?.month
  if (!month) return
  drillTitle.value = `${month} 发布的点评`
  drillVisible.value = true
  drillLoading.value = true
  try {
    const r = await trendPoint(month, scopeParams())
    applyDrill(r)
  } catch (e) {
    drillRows.value = []
    drillBlocked.value = false
  } finally {
    drillLoading.value = false
  }
}

async function openWordDrill(payload) {
  const word = typeof payload === 'string' ? payload : payload?.word
  if (!word) return
  drillTitle.value = `包含「${word}」的点评`
  drillVisible.value = true
  drillLoading.value = true
  try {
    const r = await wordDetail(word, scopeParams())
    applyDrill(r)
  } catch (e) {
    drillRows.value = []
    drillBlocked.value = false
  } finally {
    drillLoading.value = false
  }
}

function applyDrill(r) {
  drillBlocked.value = r?.allowed === false
  drillMinSample.value = r?.minSample ?? minSample.value
  drillRows.value = r?.comments || []
  drillTotal.value = drillRows.value.length
}

async function loadOptions() {
  try {
    const [t, tc] = await Promise.all([terms(), teachers()])
    options.terms = t || []
    options.teachers = tc || []
  } catch (e) {
    /* ignore */
  }
}

onMounted(() => {
  reload()
  loadOptions()
})
</script>

<style scoped>
.head-actions {
  display: flex;
  gap: 10px;
}
.f-months {
  width: 130px;
}
.filter-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  margin-bottom: 16px;
}
.f-item {
  width: 170px;
}
.chart-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}
.note-card {
  padding: 18px;
}
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
  margin-bottom: 12px;
}
.note-card ul {
  margin: 0;
  padding-left: 18px;
}
.note-card li {
  font-size: 12px;
  line-height: 1.9;
  color: var(--mc-text-2);
}
.drill {
  padding: 8px 6px;
}
.drill-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--mc-text-1);
}
.drill-sub {
  font-size: 12px;
  margin: 4px 0 16px;
}
.drill-item {
  padding: 12px 14px;
  margin-bottom: 10px;
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius-sm);
}
.di-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.di-head b {
  font-size: 13px;
  color: var(--mc-text-1);
}
.di-meta {
  font-size: 12px;
  margin: 4px 0 8px;
}
.di-content {
  font-size: 12px;
  line-height: 1.7;
  color: var(--mc-text-2);
  display: -webkit-box;
  -webkit-line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.mini-empty {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-3);
  font-size: 13px;
}
.gate-hint {
  padding: 20px;
  text-align: center;
  font-size: 13px;
  color: var(--mc-text-2);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}
@media (max-width: 1100px) {
  .chart-grid {
    grid-template-columns: 1fr;
  }
}
</style>
