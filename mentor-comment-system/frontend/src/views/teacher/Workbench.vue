<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">工作台</div>
        <div class="mc-page-sub">我的待办与教学概览，数据实时取自本人点评</div>
      </div>
      <el-button type="primary" :icon="Plus" @click="goCreate">新建点评</el-button>
    </div>

    <!-- 待办入口 -->
    <div class="todo-grid">
      <button type="button" class="mc-card todo" @click="go('/comments', { status: 'RETURNED' })">
        <div class="todo-icon returned">
          <el-icon><EditPen /></el-icon>
        </div>
        <div class="todo-body">
          <div class="todo-value mc-mono">{{ counts.returned }}</div>
          <div class="todo-label">退回修改</div>
        </div>
        <div class="todo-go">
          去处理 <el-icon><ArrowRight /></el-icon>
        </div>
      </button>
      <button type="button" class="mc-card todo" @click="go('/comments', { status: 'DRAFT' })">
        <div class="todo-icon draft">
          <el-icon><Document /></el-icon>
        </div>
        <div class="todo-body">
          <div class="todo-value mc-mono">{{ counts.draft }}</div>
          <div class="todo-label">草稿待提交</div>
        </div>
        <div class="todo-go">
          去提交 <el-icon><ArrowRight /></el-icon>
        </div>
      </button>
      <button type="button" class="mc-card todo" @click="go('/comments', { status: 'PENDING' })">
        <div class="todo-icon pending">
          <el-icon><Clock /></el-icon>
        </div>
        <div class="todo-body">
          <div class="todo-value mc-mono">{{ counts.pending }}</div>
          <div class="todo-label">审核中</div>
        </div>
        <div class="todo-go">
          查看 <el-icon><ArrowRight /></el-icon>
        </div>
      </button>
      <button type="button" class="mc-card todo" @click="go('/feedback')">
        <div class="todo-icon fb">
          <el-icon><ChatDotSquare /></el-icon>
        </div>
        <div class="todo-body">
          <div class="todo-value mc-mono">{{ counts.published }}</div>
          <div class="todo-label">已发布点评</div>
        </div>
        <div class="todo-go">
          看反馈 <el-icon><ArrowRight /></el-icon>
        </div>
      </button>
    </div>

    <div class="wb-grid">
      <!-- 最近点评 -->
      <div class="mc-card recent">
        <div class="sec-head">
          <span class="sec-title">最近点评</span>
          <el-button text type="primary" @click="go('/comments')"
            >全部 <el-icon><ArrowRight /></el-icon
          ></el-button>
        </div>
        <div v-for="r in recent" :key="r.id" class="recent-row" @click="go('/comments')">
          <div class="rr-main">
            <b>{{ r.studentName }}</b>
            <span class="rr-topic">{{ r.topic }}</span>
          </div>
          <div class="rr-meta">
            <StatusTag :row="r" />
            <span class="mc-muted">{{ fmtShort(r.updatedAt || r.createdAt) }}</span>
          </div>
        </div>
        <div v-if="!recent.length && !loading" class="mini-empty">
          还没有点评记录，点右上角「新建点评」开始
        </div>
      </div>

      <!-- 我的教学概览 + 快捷入口 -->
      <div class="mc-card side">
        <div class="sec-title">教学概览</div>
        <div class="stat-row">
          <div>
            <b class="mc-mono">{{ students }}</b
            ><span>指导学生</span>
          </div>
          <div>
            <b class="mc-mono">{{ counts.published }}</b
            ><span>已发布</span>
          </div>
          <div>
            <b class="mc-mono">{{ counts.lowConfidence }}</b
            ><span>待复核</span>
          </div>
        </div>
        <div class="sec-title" style="margin-top: 22px">快捷入口</div>
        <div class="quick-list">
          <button v-for="q in quickLinks" :key="q.path" type="button" @click="go(q.path)">
            <el-icon><component :is="q.icon" /></el-icon>
            <b>{{ q.label }}</b>
            <el-icon class="q-arrow"><ArrowRight /></el-icon>
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { Plus, EditPen, Document, Clock, ChatDotSquare, ArrowRight } from '@element-plus/icons-vue'
import StatusTag from '../../components/StatusTag.vue'
import { pageTeacher } from '../../api/comment'
import { myStudents } from '../../api/person'
import { myDashboard } from '../../api/report'
import { fmtShort } from '../../utils/status'

const router = useRouter()
const loading = ref(false)
const recent = ref([])
const students = ref(0)
const counts = reactive({ returned: 0, draft: 0, pending: 0, published: 0, lowConfidence: 0 })

const quickLinks = [
  { path: '/my-students', label: '我的学生', icon: 'User' },
  { path: '/my-stats', label: '我的画像', icon: 'TrendCharts' },
  { path: '/ai-writer', label: 'AI 写作助手', icon: 'MagicStick' }
]

function go(path, query) {
  router.push(query ? { path, query } : path)
}
function goCreate() {
  router.push({ path: '/comments', query: { create: '1' } })
}

async function load() {
  loading.value = true
  try {
    // 待办数字一律取服务端计数（myKpi 已算好），不再拉 200 条在前端 filter：
    // ① 分页硬上限就是 200（AppConfig.setMaxLimit），超过后数字会静默少算；
    // ② 少算的恰好是最久没动的那批，也就是最该被提醒的草稿。
    const [page, stu, dash] = await Promise.all([
      pageTeacher({ page: 1, size: 6 }),
      myStudents(),
      myDashboard({ months: 6 })
    ])
    recent.value = page.records || []
    students.value = (stu || []).length
    const k = dash?.kpi || {}
    counts.draft = k.draft ?? 0
    counts.pending = k.pending ?? 0
    counts.returned = k.returned ?? 0
    counts.published = k.published ?? 0
    counts.lowConfidence = k.lowConfidence ?? 0
  } catch (e) {
    // 单个请求失败不应让整个工作台白屏：计数保持上一次的值，页面其余部分照常渲染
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
.todo-icon.returned {
  color: var(--st-returned-fg);
  background: var(--st-returned-bg);
}
.todo-icon.draft {
  color: var(--st-draft-fg);
  background: var(--st-draft-bg);
}
.todo-icon.pending {
  color: var(--st-pending-fg);
  background: var(--st-pending-bg);
}
.todo-icon.fb {
  color: var(--st-published-fg);
  background: var(--st-published-bg);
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
  grid-template-columns: 1.3fr 1fr;
  gap: 16px;
}
.recent,
.side {
  padding: 18px;
}
.sec-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
}
.recent-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 4px;
  border-bottom: 1px solid var(--mc-border-weak);
  cursor: pointer;
}
.recent-row:last-child {
  border-bottom: none;
}
.recent-row:hover {
  background: var(--mc-hover);
}
.rr-main {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.rr-main b {
  font-size: 13px;
  color: var(--mc-text-1);
}
.rr-topic {
  font-size: 12px;
  color: var(--mc-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.rr-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
  flex-shrink: 0;
}
.stat-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-top: 14px;
}
.stat-row div {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 12px;
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius-sm);
}
.stat-row b {
  font-size: 24px;
  color: var(--mc-text-1);
}
.stat-row span {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 4px;
}
.quick-list {
  margin-top: 6px;
}
.quick-list button {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 8px;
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
  color: var(--mc-primary);
  font-size: var(--icon-sm);
}
.quick-list b {
  font-size: 13px;
  font-weight: 500;
  color: var(--mc-text-1);
}
.q-arrow {
  margin-left: auto;
  color: var(--mc-text-3);
}
.mini-empty {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-3);
  font-size: 13px;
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
