<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">工作台</div>
        <div class="mc-page-sub">今日待办与系统概览，数据实时取自点评与审核记录</div>
      </div>
      <el-tag type="info" effect="plain" round>{{ today }}</el-tag>
    </div>

    <!-- 待办入口：数字即链接，一眼看到需要处理的积压 -->
    <div class="todo-grid">
      <button type="button" class="mc-card todo" @click="go('/review', { tab: 'pending' })">
        <div class="todo-icon warn">
          <el-icon><Stamp /></el-icon>
        </div>
        <div class="todo-body">
          <div class="todo-value mc-mono">{{ kpi.pending }}</div>
          <div class="todo-label">待审核</div>
        </div>
        <div class="todo-go">
          去处理 <el-icon><ArrowRight /></el-icon>
        </div>
      </button>
      <button type="button" class="mc-card todo" @click="go('/review', { tab: 'unpublished' })">
        <div class="todo-icon info">
          <el-icon><Promotion /></el-icon>
        </div>
        <div class="todo-body">
          <div class="todo-value mc-mono">{{ kpi.unpublished }}</div>
          <div class="todo-label">待发布</div>
        </div>
        <div class="todo-go">
          去发布 <el-icon><ArrowRight /></el-icon>
        </div>
      </button>
      <button type="button" class="mc-card todo" @click="go('/precheck')">
        <div class="todo-icon primary">
          <el-icon><MagicStick /></el-icon>
        </div>
        <div class="todo-body">
          <div class="todo-value mc-mono">{{ kpi.lowConfidence }}</div>
          <div class="todo-label">待复核（情感灰区）</div>
        </div>
        <div class="todo-go">
          去预审 <el-icon><ArrowRight /></el-icon>
        </div>
      </button>
      <button type="button" class="mc-card todo" @click="go('/sentiment')">
        <div class="todo-icon ok">
          <el-icon><DataAnalysis /></el-icon>
        </div>
        <div class="todo-body">
          <div class="todo-value mc-mono">{{ kpi.published }}</div>
          <div class="todo-label">已发布点评</div>
        </div>
        <div class="todo-go">
          看分析 <el-icon><ArrowRight /></el-icon>
        </div>
      </button>
    </div>

    <div class="wb-grid">
      <!-- 快捷操作 -->
      <div class="mc-card quick">
        <div class="sec-title">快捷入口</div>
        <div class="quick-list">
          <button v-for="q in quickLinks" :key="q.path" type="button" @click="go(q.path)">
            <el-icon><component :is="q.icon" /></el-icon>
            <span class="q-text">
              <b>{{ q.label }}</b>
              <small>{{ q.desc }}</small>
            </span>
            <el-icon class="q-arrow"><ArrowRight /></el-icon>
          </button>
        </div>
      </div>

      <!-- 流程概览 -->
      <div class="mc-card flow">
        <div class="sec-title">点评流程概览</div>
        <div v-for="s in flowRows" :key="s.label" class="flow-row">
          <span class="f-label">{{ s.label }}</span>
          <div class="f-bar"><i :style="{ width: s.pct + '%', background: s.color }" /></div>
          <span class="f-value mc-mono">{{ s.value }}</span>
        </div>
        <div class="flow-foot">共 {{ kpi.total }} 条点评（含草稿 / 待审 / 退回 / 驳回）</div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { Stamp, Promotion, MagicStick, DataAnalysis, ArrowRight } from '@element-plus/icons-vue'
import { dashboard } from '../../api/report'
import { pendingCount } from '../../api/audit'

const router = useRouter()
const loading = ref(false)
const dash = ref(null)
const pending = ref(0)

const today = computed(() => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
})

const kpi = computed(() => {
  const k = dash.value?.kpi || {}
  return {
    total: k.total ?? 0,
    published: k.published ?? 0,
    pending: k.pending ?? pending.value,
    unpublished: k.unpublished ?? 0,
    lowConfidence: k.lowConfidence ?? 0,
    returned: k.returned ?? 0,
    rejected: k.rejected ?? 0,
    draft: k.draft ?? 0
  }
})

const flowRows = computed(() => {
  const k = kpi.value
  const max = Math.max(k.total, 1)
  const pct = (v) => Math.round((v / max) * 100)
  return [
    { label: '草稿', value: k.draft, pct: pct(k.draft), color: 'var(--st-draft-fg)' },
    { label: '待审核', value: k.pending, pct: pct(k.pending), color: 'var(--st-pending-fg)' },
    {
      label: '待发布',
      value: k.unpublished,
      pct: pct(k.unpublished),
      color: 'var(--st-approved-fg)'
    },
    { label: '已发布', value: k.published, pct: pct(k.published), color: 'var(--st-published-fg)' },
    { label: '退回修改', value: k.returned, pct: pct(k.returned), color: 'var(--st-returned-fg)' },
    { label: '已驳回', value: k.rejected, pct: pct(k.rejected), color: 'var(--st-rejected-fg)' }
  ]
})

const quickLinks = [
  { path: '/reports', label: '报表中心', desc: '导出点评汇总与明细', icon: 'Download' },
  { path: '/people', label: '师生管理', desc: '维护师生档案与指导关系', icon: 'UserFilled' },
  { path: '/precheck', label: '智能预审', desc: '规则引擎辅助审核判断', icon: 'MagicStick' },
  { path: '/ai-config', label: 'AI 配置', desc: '管理大模型密钥与端点', icon: 'Setting' }
]

function go(path, query) {
  router.push(query ? { path, query } : path)
}

async function load() {
  loading.value = true
  try {
    const [d, pc] = await Promise.all([dashboard({}), pendingCount()])
    dash.value = d
    pending.value = pc?.pending || 0
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.todo-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin-bottom: 16px;
}
.todo {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px;
  font: inherit;
  text-align: left;
  cursor: pointer;
  color: inherit;
  transition:
    border-color 0.15s,
    box-shadow 0.15s,
    transform 0.15s;
}
.todo:hover {
  border-color: var(--mc-hover-border);
  box-shadow: var(--mc-shadow-hover);
  transform: translateY(-1px);
}
.todo-icon {
  width: 44px;
  height: 44px;
  border-radius: var(--mc-radius);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: var(--icon-md);
  flex-shrink: 0;
}
.todo-icon.warn {
  color: var(--st-pending-fg);
  background: var(--st-pending-bg);
}
.todo-icon.info {
  color: var(--st-approved-fg);
  background: var(--st-approved-bg);
}
.todo-icon.primary {
  color: var(--mc-primary);
  background: var(--mc-primary-weak);
}
.todo-icon.ok {
  color: var(--st-published-fg);
  background: var(--st-published-bg);
}
.todo-body {
  min-width: 0;
}
.todo-value {
  font-size: 24px;
  font-weight: 700;
  line-height: 1;
  color: var(--mc-text-1);
}
.todo-label {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 6px;
}
.todo-go {
  margin-left: auto;
  font-size: 12px;
  color: var(--mc-primary);
  white-space: nowrap;
  display: flex;
  align-items: center;
  gap: 2px;
}
.wb-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
  padding-bottom: 12px;
  border-bottom: 1px solid var(--mc-border-weak);
  margin-bottom: 6px;
}
.quick,
.flow {
  padding: 18px;
}
.quick-list button {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 8px;
  border: none;
  background: none;
  cursor: pointer;
  font: inherit;
  color: inherit;
  border-radius: var(--mc-radius-sm);
  text-align: left;
}
.quick-list button:hover {
  background: var(--mc-hover);
}
.quick-list button > .el-icon:first-child {
  font-size: var(--icon-sm);
  color: var(--mc-primary);
  width: 34px;
  height: 34px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--mc-primary-weak);
  border-radius: var(--mc-radius-sm);
}
.q-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.q-text b {
  font-size: 13px;
  font-weight: 500;
  color: var(--mc-text-1);
}
.q-text small {
  font-size: 12px;
  color: var(--mc-text-3);
}
.q-arrow {
  margin-left: auto;
  color: var(--mc-text-3);
}
.flow-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
}
.f-label {
  width: 68px;
  font-size: 12px;
  color: var(--mc-text-2);
  flex-shrink: 0;
}
.f-bar {
  flex: 1;
  height: 8px;
  background: var(--mc-surface-3);
  border-radius: var(--mc-radius-sm);
  overflow: hidden;
}
.f-bar i {
  display: block;
  height: 100%;
  border-radius: var(--mc-radius-sm);
  opacity: 0.85;
}
.f-value {
  width: 40px;
  text-align: right;
  font-size: 13px;
  color: var(--mc-text-1);
}
.flow-foot {
  margin-top: 12px;
  font-size: 12px;
  color: var(--mc-text-3);
}

@media (max-width: 1100px) {
  .todo-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .wb-grid {
    grid-template-columns: 1fr;
  }
}
</style>
