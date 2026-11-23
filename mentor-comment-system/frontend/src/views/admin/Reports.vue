<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">报表中心</div>
        <div class="mc-page-sub">
          按学期 / 导师 / 班级导出已发布点评，生成汇总与明细两个 sheet 的 Excel
        </div>
      </div>
      <el-button type="primary" :icon="Download" :loading="exporting" @click="onExport">
        导出报表
      </el-button>
    </div>

    <!-- 导出范围 -->
    <div class="mc-card scope-card">
      <div class="sec-title">导出范围</div>
      <div class="scope-grid">
        <div class="scope-item">
          <label>学期</label>
          <el-select v-model="filters.term" placeholder="全部学期" clearable class="f-item">
            <el-option v-for="t in options.terms" :key="t" :label="t" :value="t" />
          </el-select>
        </div>
        <div class="scope-item">
          <label>导师</label>
          <el-select
            v-model="filters.teacherId"
            placeholder="全部导师"
            clearable
            filterable
            class="f-item"
          >
            <el-option v-for="t in options.teachers" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </div>
        <div class="scope-item">
          <label>班级</label>
          <el-select
            v-model="filters.clazzId"
            placeholder="全部班级"
            clearable
            filterable
            class="f-item"
          >
            <el-option v-for="c in options.clazz" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </div>
        <div class="scope-item">
          <label>重置</label>
          <el-button :icon="RefreshLeft" @click="resetFilters">清除筛选</el-button>
        </div>
      </div>
    </div>

    <!-- 范围预览：导出前先看会导出多少条 -->
    <div class="preview-grid">
      <div v-for="p in previewCards" :key="p.key" class="mc-card pv">
        <div class="pv-icon" :style="{ color: p.color, background: p.bg }">
          <el-icon><component :is="p.icon" /></el-icon>
        </div>
        <div>
          <div class="pv-value mc-mono">{{ p.value }}</div>
          <div class="pv-label">{{ p.label }}</div>
        </div>
      </div>
    </div>

    <div class="sheet-grid">
      <!-- 导出内容说明 -->
      <div class="mc-card sheet-card">
        <div class="sec-title">导出文件内容</div>
        <div class="sheet-block">
          <div class="sheet-name">
            <el-icon><Document /></el-icon> Sheet 1 · 统计汇总
          </div>
          <ul>
            <li>情感倾向分布（正向 / 中性 / 负向）及占比</li>
            <li>点评流程指标汇总（草稿 / 待审 / 已发布等）</li>
            <li>聚合占比遵循最小样本门槛，样本不足时注明而非给出误导性比例</li>
          </ul>
        </div>
        <div class="sheet-block">
          <div class="sheet-name">
            <el-icon><Files /></el-icon> Sheet 2 · 点评明细
          </div>
          <ul>
            <li>逐条已发布点评：学生、导师、班级、学期、主题、正文</li>
            <li>情感标签与发布时间</li>
            <li>明细行不受聚合门槛限制，但仅教务可导出</li>
          </ul>
        </div>
      </div>

      <!-- 口径说明 -->
      <div class="mc-card note-card">
        <div class="sec-title">口径与隐私</div>
        <ul class="note-list">
          <li>导出仅包含<b>已发布</b>点评，草稿、待审、退回、驳回不在范围内。</li>
          <li>筛选范围由学期 / 导师 / 班级决定，不受统计页「近 N 个月」时间窗影响。</li>
          <li>明细含学生个人信息，导出行为会记入操作日志，请按数据管理要求使用。</li>
          <li>文件名为系统自动生成，含导出时间，便于归档追溯。</li>
        </ul>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Download, RefreshLeft, Document, Files } from '@element-plus/icons-vue'
import { dashboard, exportReport } from '../../api/report'
import { terms, teachers, clazzOptions } from '../../api/person'

const loading = ref(false)
const exporting = ref(false)
const dash = ref(null)
const filters = reactive({ term: '', teacherId: null, clazzId: null })
const options = reactive({ terms: [], teachers: [], clazz: [] })

const previewCards = computed(() => {
  const k = dash.value?.kpi || {}
  return [
    {
      key: 'published',
      label: '将导出已发布',
      value: k.published ?? '—',
      icon: 'Document',
      color: 'var(--st-published-fg)',
      bg: 'var(--st-published-bg)'
    },
    {
      key: 'total',
      label: '点评总数（参考）',
      value: k.total ?? '—',
      icon: 'DataAnalysis',
      color: 'var(--mc-primary)',
      bg: 'var(--mc-primary-weak)'
    },
    {
      key: 'sentiment',
      label: '情感样本',
      value: dash.value?.sentiment?.total ?? '—',
      icon: 'TrendCharts',
      color: 'var(--st-approved-fg)',
      bg: 'var(--st-approved-bg)'
    }
  ]
})

function scopeParams() {
  const p = {}
  if (filters.term) p.term = filters.term
  if (filters.teacherId) p.teacherId = filters.teacherId
  if (filters.clazzId) p.clazzId = filters.clazzId
  return p
}

async function load() {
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
  filters.clazzId = null
  load()
}

async function onExport() {
  exporting.value = true
  try {
    await exportReport(scopeParams())
    ElMessage.success('报表已开始下载')
  } catch (e) {
    /* download 内部已提示 */
  } finally {
    exporting.value = false
  }
}

async function loadOptions() {
  try {
    const [t, tc, c] = await Promise.all([terms(), teachers(), clazzOptions()])
    options.terms = t || []
    options.teachers = tc || []
    options.clazz = c || []
  } catch (e) {
    /* 选项失败不阻塞 */
  }
}

onMounted(() => {
  load()
  loadOptions()
})
</script>

<style scoped>
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
  margin-bottom: 14px;
}
.scope-card {
  padding: 18px;
  margin-bottom: 16px;
}
.scope-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.scope-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.scope-item label {
  font-size: 12px;
  color: var(--mc-text-3);
}
.preview-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  margin-bottom: 16px;
}
.pv {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px;
}
.pv-icon {
  width: 44px;
  height: 44px;
  border-radius: var(--mc-radius);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: var(--icon-md);
}
.pv-value {
  font-size: 24px;
  font-weight: 700;
  line-height: 1;
  color: var(--mc-text-1);
}
.pv-label {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 6px;
}
.sheet-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 16px;
}
.sheet-card,
.note-card {
  padding: 18px;
}
.sheet-block {
  padding: 12px 0;
  border-bottom: 1px solid var(--mc-border-weak);
}
.sheet-block:last-child {
  border-bottom: none;
}
.sheet-name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-primary);
  margin-bottom: 10px;
}
.sheet-block ul,
.note-list {
  margin: 0;
  padding-left: 18px;
}
.sheet-block li,
.note-list li {
  font-size: 12px;
  line-height: 1.9;
  color: var(--mc-text-2);
}
@media (max-width: 1100px) {
  .scope-grid,
  .preview-grid,
  .sheet-grid {
    grid-template-columns: 1fr;
  }
}
</style>
