<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">反馈中心</div>
        <div class="mc-page-sub">
          学生对已发布点评的反馈。反馈对象是「点评是否有帮助」，不是对导师的评价，不进情感统计
        </div>
      </div>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
    </div>

    <div class="mc-card stats-card">
      <div class="st ok">
        <b class="mc-mono">{{ helpfulCount }}</b
        ><span>有帮助</span>
      </div>
      <div class="st warn">
        <b class="mc-mono">{{ notHelpfulCount }}</b
        ><span>帮助不大</span>
      </div>
      <div class="st">
        <b class="mc-mono">{{ publishedCount }}</b
        ><span>已发布点评</span>
      </div>
      <div class="st">
        <b class="mc-mono">{{ rate }}</b
        ><span>反馈率</span>
      </div>
    </div>

    <div class="mc-card filter-bar">
      <el-select v-model="filter" class="f-filter" @change="applyFilter">
        <el-option label="全部反馈" value="all" />
        <el-option label="仅有帮助" value="1" />
        <el-option label="仅帮助不大" value="0" />
      </el-select>
      <div class="f-spacer" />
      <span class="mc-muted tip">点条目查看反馈原文</span>
    </div>

    <div class="mc-card table-card">
      <el-table :data="shown" stripe row-key="id" style="width: 100%" @row-click="openDetail">
        <el-table-column label="学生" width="120">
          <template #default="{ row }"
            ><b>{{ row.studentName }}</b></template
          >
        </el-table-column>
        <el-table-column prop="topic" label="点评主题" min-width="200" show-overflow-tooltip />
        <el-table-column prop="term" label="学期" width="110" />
        <el-table-column label="反馈" width="120">
          <template #default="{ row }">
            <el-tag
              :type="row.feedbackHelpful === 1 ? 'success' : 'warning'"
              size="small"
              effect="light"
            >
              {{ row.feedbackHelpful === 1 ? '有帮助' : '帮助不大' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="补充说明" min-width="180">
          <template #default="{ row }">
            <span class="mc-muted">{{ fbPreview[row.id] || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="" width="50">
          <template #default
            ><el-icon class="row-arrow"><ArrowRight /></el-icon
          ></template>
        </el-table-column>
      </el-table>
      <div v-if="!shown.length && !loading" class="mini-empty">
        <el-icon><ChatDotSquare /></el-icon>
        <div>还没有收到反馈。点评发布给学生后，这里会显示他们的反馈。</div>
      </div>
    </div>

    <!-- 反馈详情 -->
    <el-dialog v-model="detailVisible" title="反馈详情" width="560px" destroy-on-close>
      <template v-if="current">
        <div class="dl-head">
          <b>{{ current.topic }}</b>
          <el-tag
            :type="current.feedbackHelpful === 1 ? 'success' : 'warning'"
            size="small"
            effect="light"
          >
            {{ current.feedbackHelpful === 1 ? '有帮助' : '帮助不大' }}
          </el-tag>
        </div>
        <div class="dl-meta mc-muted">{{ current.studentName }} · {{ current.term }}</div>
        <div class="dl-sec">
          <div class="sec-title">学生的补充说明</div>
          <div class="dl-fb">{{ currentFeedback?.content || '（未填写补充说明）' }}</div>
        </div>
        <div class="dl-sec">
          <div class="sec-title">对应的点评正文</div>
          <div class="dl-content">{{ current.content || '' }}</div>
        </div>
        <div class="dl-note">
          反馈仅用于了解点评是否有帮助，不构成对你的评价，也不进入任何排名统计。
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { Refresh, ArrowRight, ChatDotSquare } from '@element-plus/icons-vue'
import { pageTeacher, detail } from '../../api/comment'

const loading = ref(false)
const allRows = ref([])
const fbPreview = reactive({})
const filter = ref('all')
const detailVisible = ref(false)
const current = ref(null)
const currentFeedback = ref(null)

const feedbackRows = computed(() =>
  allRows.value.filter((r) => r.feedbackHelpful !== null && r.feedbackHelpful !== undefined)
)
const shown = computed(() => {
  if (filter.value === 'all') return feedbackRows.value
  return feedbackRows.value.filter((r) => String(r.feedbackHelpful) === filter.value)
})
const helpfulCount = computed(
  () => feedbackRows.value.filter((r) => r.feedbackHelpful === 1).length
)
const notHelpfulCount = computed(
  () => feedbackRows.value.filter((r) => r.feedbackHelpful === 0).length
)
const publishedCount = computed(
  () => allRows.value.filter((r) => r.published || r.publishedAt).length
)
const rate = computed(() =>
  publishedCount.value
    ? Math.round((feedbackRows.value.length / publishedCount.value) * 100) + '%'
    : '—'
)

function applyFilter() {
  /* computed 已响应 */
}

async function load() {
  loading.value = true
  try {
    const r = await pageTeacher({ page: 1, size: 200 })
    allRows.value = r.records || []
    // 对有反馈的行，逐条拿反馈正文（已发布点评数量有限，且这是低频页）
    const fbRows = allRows.value.filter(
      (x) => x.feedbackHelpful !== null && x.feedbackHelpful !== undefined
    )
    await Promise.all(
      fbRows.map(async (row) => {
        try {
          const d = await detail(row.id)
          const fb = d?.feedback
          if (fb?.content) fbPreview[row.id] = fb.content.slice(0, 40)
        } catch (e) {
          /* 单条失败不影响整体 */
        }
      })
    )
  } finally {
    loading.value = false
  }
}

async function openDetail(row) {
  current.value = row
  currentFeedback.value = null
  detailVisible.value = true
  try {
    const d = await detail(row.id)
    currentFeedback.value = d?.feedback || null
  } catch (e) {
    /* ignore */
  }
}

onMounted(load)
</script>

<style scoped>
.stats-card {
  display: flex;
  gap: 40px;
  padding: 18px 24px;
  margin-bottom: 16px;
}
.st {
  display: flex;
  flex-direction: column;
}
.st b {
  font-size: 24px;
  color: var(--mc-text-1);
}
.st.ok b {
  color: var(--st-published-fg);
}
.st.warn b {
  color: var(--st-returned-fg);
}
.st span {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 4px;
}
.filter-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  margin-bottom: 14px;
}
.f-filter {
  width: 160px;
}
.f-spacer {
  flex: 1;
}
.tip {
  font-size: 12px;
}
.table-card {
  padding: 4px;
}
.table-card :deep(.el-table__row) {
  cursor: pointer;
}
.row-arrow {
  color: var(--mc-text-3);
}
.mini-empty {
  padding: 40px;
  text-align: center;
  color: var(--mc-text-3);
  font-size: 13px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}
.mini-empty .el-icon {
  font-size: var(--icon-lg);
}
.dl-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.dl-head b {
  font-size: 16px;
  color: var(--mc-text-1);
}
.dl-meta {
  font-size: 12px;
  margin: 6px 0 18px;
}
.dl-sec {
  margin-bottom: 16px;
}
.sec-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-1);
  margin-bottom: 8px;
}
.dl-fb,
.dl-content {
  font-size: 13px;
  line-height: 1.8;
  color: var(--mc-text-2);
  white-space: pre-wrap;
  padding: 12px;
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius-sm);
}
.dl-note {
  font-size: 12px;
  color: var(--mc-text-3);
  padding-top: 12px;
  border-top: 1px solid var(--mc-border-weak);
}
</style>
