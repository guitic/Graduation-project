<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">情感分析</div>
        <div class="mc-page-sub">
          基于点评文本本身的情感倾向，按学期 / 导师 /
          班级筛选；样本不足时不展示占比，避免从少量数据反推个人
        </div>
      </div>
      <span class="method-tag"
        >方法 <b>{{ dash?.methodVersion || 'lexicon-v1' }}</b></span
      >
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
      <el-select
        v-model="filters.clazzId"
        placeholder="全部班级"
        clearable
        filterable
        class="f-item"
        @change="reload"
      >
        <el-option v-for="c in options.clazz" :key="c.id" :label="c.name" :value="c.id" />
      </el-select>
      <el-button text :icon="RefreshLeft" @click="resetFilters">重置</el-button>
    </div>

    <div class="sent-layout">
      <div class="mc-card chart-wrap">
        <SentimentCard :data="dash?.sentiment" :min-sample="minSample" />
      </div>
      <div class="mc-card breakdown">
        <div class="sec-title">情感构成</div>
        <div v-for="s in breakdownRows" :key="s.key" class="bd-row">
          <div class="bd-head">
            <span class="bd-dot" :style="{ background: s.color }" />
            <span class="bd-label">{{ s.label }}</span>
            <span class="bd-num mc-mono">{{ s.value }} 条</span>
          </div>
          <div class="bd-bar"><i :style="{ width: s.pct + '%', background: s.color }" /></div>
          <div class="bd-pct mc-mono">{{ s.pctText }}</div>
        </div>
        <div class="bd-foot">仅统计已发布点评；占比在样本 {{ minSample }} 条以下不计算。</div>
      </div>
    </div>

    <!-- 情感明细：点条目查看可解释性 -->
    <div class="mc-card detail-card">
      <div class="sec-title">点评情感明细（点条目查看分析依据）</div>
      <el-table :data="rows" stripe size="small" style="width: 100%" @row-click="openExplain">
        <el-table-column prop="topic" label="主题" min-width="170" show-overflow-tooltip />
        <el-table-column prop="studentName" label="学生" width="110" />
        <el-table-column prop="teacherName" label="导师" width="110" />
        <el-table-column label="情感" width="100">
          <template #default="{ row }"
            ><SentimentTag :label="row.sentimentLabel" :low-confidence="row.lowConfidence"
          /></template>
        </el-table-column>
        <el-table-column prop="term" label="学期" width="110" />
        <el-table-column label="" width="60">
          <template #default
            ><el-icon class="row-arrow"><ArrowRight /></el-icon
          ></template>
        </el-table-column>
      </el-table>
      <div v-if="!rows.length && !loading" class="mini-empty">当前范围内暂无已发布点评</div>
      <div v-if="total > query.size" class="pager">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          layout="total, prev, pager, next"
          background
          @current-change="loadRows"
        />
      </div>
    </div>

    <!-- 可解释性抽屉 -->
    <el-drawer v-model="explainVisible" size="520px" :with-header="false" destroy-on-close>
      <div v-if="explainRow" class="explain">
        <div class="ex-title">分析依据 · {{ explainRow.topic }}</div>
        <div class="ex-sub mc-muted">命中词与权重（含否定处理），仅教务可见</div>
        <div v-loading="explainLoading">
          <template v-if="explainData">
            <div v-for="(grp, name) in explainData" :key="name" class="ex-group">
              <div class="ex-group-title">{{ groupLabel(name) }}</div>
              <div v-if="Array.isArray(grp)" class="ex-words">
                <el-tag v-for="(w, i) in grp" :key="i" size="small" effect="light" class="ex-word">
                  {{ wordText(w) }}
                </el-tag>
              </div>
              <div v-else class="ex-json">{{ grp }}</div>
            </div>
          </template>
          <div v-else class="mini-empty">该点评暂无可解释数据</div>
        </div>
        <div class="ex-content">
          <div class="sec-title">点评正文</div>
          <div class="raw-text">{{ explainRow.content }}</div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { RefreshLeft, ArrowRight } from '@element-plus/icons-vue'
import SentimentCard from '../../components/dashboard/SentimentCard.vue'
import SentimentTag from '../../components/SentimentTag.vue'
import { dashboard, sentiment, commentSentiment } from '../../api/report'
import { pageAdmin } from '../../api/comment'
import { terms, teachers, clazzOptions } from '../../api/person'
import { limits } from '../../utils/limits'

const loading = ref(false)
const dash = ref(null)
const sentimentData = ref(null)
const rows = ref([])
const total = ref(0)
const filters = reactive({ term: '', teacherId: null, clazzId: null })
const options = reactive({ terms: [], teachers: [], clazz: [] })
const query = reactive({ page: 1, size: 10 })

const explainVisible = ref(false)
const explainRow = ref(null)
const explainData = ref(null)
const explainLoading = ref(false)

const minSample = computed(() => dash.value?.sentiment?.minSample ?? limits.minSample)
const breakdownRows = computed(() => {
  const s = sentimentData.value || dash.value?.sentiment || {}
  const totalN = s.total || 0
  const mk = (key, label, value, color) => ({
    key,
    label,
    value: value ?? 0,
    color,
    pct: totalN ? Math.round(((value ?? 0) / totalN) * 100) : 0,
    pctText: s.enough && s[key + 'Rate'] != null ? (s[key + 'Rate'] * 100).toFixed(1) + '%' : '—'
  })
  return [
    mk('positive', '正向', s.positive, 'var(--sn-pos)'),
    mk('neutral', '中性', s.neutral, 'var(--sn-neu)'),
    mk('negative', '负向', s.negative, 'var(--sn-neg)')
  ]
})

function scopeParams() {
  const p = {}
  if (filters.term) p.term = filters.term
  if (filters.teacherId) p.teacherId = filters.teacherId
  if (filters.clazzId) p.clazzId = filters.clazzId
  return p
}

async function reload() {
  query.page = 1
  loading.value = true
  try {
    const scope = scopeParams()
    const [d, s] = await Promise.all([dashboard(scope), sentiment(scope)])
    dash.value = d
    sentimentData.value = s
    await loadRows()
  } finally {
    loading.value = false
  }
}

async function loadRows() {
  const r = await pageAdmin({ ...scopeParams(), page: query.page, size: query.size })
  rows.value = r.records || []
  total.value = r.total || 0
}

function resetFilters() {
  filters.term = ''
  filters.teacherId = null
  filters.clazzId = null
  reload()
}

async function openExplain(row) {
  explainRow.value = row
  explainData.value = null
  explainVisible.value = true
  explainLoading.value = true
  try {
    explainData.value = await commentSentiment(row.id)
  } catch (e) {
    explainData.value = null
  } finally {
    explainLoading.value = false
  }
}

function groupLabel(name) {
  const map = {
    positive: '正向词',
    neutral: '中性词',
    negative: '负向词',
    hits: '命中词',
    negated: '被否定'
  }
  return map[name] || name
}
function wordText(w) {
  if (typeof w === 'string') return w
  return `${w.word || w.term || ''}${w.weight != null ? ' (' + w.weight + ')' : ''}`
}

async function loadOptions() {
  try {
    const [t, tc, c] = await Promise.all([terms(), teachers(), clazzOptions()])
    options.terms = t || []
    options.teachers = tc || []
    options.clazz = c || []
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
.method-tag {
  font-size: 12px;
  color: var(--mc-text-3);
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
.sent-layout {
  display: grid;
  grid-template-columns: 1.3fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}
.chart-wrap {
  padding: 12px;
}
.breakdown {
  padding: 18px;
}
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
  margin-bottom: 14px;
}
.bd-row {
  position: relative;
  margin-bottom: 16px;
}
.bd-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.bd-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
}
.bd-label {
  font-size: 13px;
  color: var(--mc-text-2);
}
.bd-num {
  margin-left: auto;
  font-size: 13px;
  color: var(--mc-text-1);
}
.bd-bar {
  height: 8px;
  background: var(--mc-surface-3);
  border-radius: var(--mc-radius-sm);
  overflow: hidden;
}
.bd-bar i {
  display: block;
  height: 100%;
  border-radius: var(--mc-radius-sm);
  opacity: 0.85;
}
.bd-pct {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 4px;
  text-align: right;
}
.bd-foot {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 8px;
  padding-top: 12px;
  border-top: 1px solid var(--mc-border-weak);
}
.detail-card {
  padding: 18px;
}
.row-arrow {
  color: var(--mc-text-3);
}
.detail-card :deep(.el-table__row) {
  cursor: pointer;
}
.mini-empty {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-3);
  font-size: 13px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  padding-top: 12px;
}
.explain {
  padding: 8px 6px;
}
.ex-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--mc-text-1);
}
.ex-sub {
  font-size: 12px;
  margin: 4px 0 18px;
}
.ex-group {
  margin-bottom: 16px;
}
.ex-group-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--mc-text-1);
  margin-bottom: 8px;
}
.ex-words {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.ex-word {
  font-size: 12px;
}
.ex-json {
  font-size: 12px;
  color: var(--mc-text-2);
}
.ex-content {
  padding: 14px;
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius);
  margin-top: 16px;
}
.raw-text {
  font-size: 13px;
  line-height: 1.8;
  color: var(--mc-text-2);
  white-space: pre-wrap;
}
@media (max-width: 1100px) {
  .sent-layout {
    grid-template-columns: 1fr;
  }
}
</style>
