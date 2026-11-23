<template>
  <div class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">智能预审</div>
        <div class="mc-page-sub">
          规则引擎辅助审核判断，只产出建议、不改动点评状态；结论含内部判断，仅教务可见
        </div>
      </div>
      <div class="head-actions">
        <el-tag type="info" effect="plain" round>{{ ruleMeta }}</el-tag>
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button type="primary" :icon="MagicStick" :loading="batching" @click="precheckPage">
          预审本页
        </el-button>
      </div>
    </div>

    <div class="mc-card filter-bar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索主题 / 学生姓名"
        clearable
        class="f-search"
        :prefix-icon="Search"
        @keyup.enter="onSearch"
        @clear="onSearch"
      />
      <el-button :icon="Search" @click="onSearch">查询</el-button>
      <div class="f-spacer" />
      <span class="mc-muted tip">点「预审」查看建议；「预审本页」批量处理当前页（≤50 条）</span>
    </div>

    <div v-loading="loading" class="mc-card table-card">
      <el-table :data="rows" stripe row-key="id">
        <el-table-column label="学生" min-width="120">
          <template #default="{ row }">
            <div class="stu">
              <span class="stu-name">{{ row.studentName }}</span>
              <span class="stu-no">{{ row.studentNo }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="topic" label="指导主题" min-width="160" show-overflow-tooltip />
        <el-table-column prop="term" label="学期" width="110" />
        <el-table-column label="预审建议" width="120">
          <template #default="{ row }"><PrecheckTag :view="viewMap[row.id]" show-score /></template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              text
              type="primary"
              size="small"
              :loading="busyId === row.id"
              @click="openOne(row)"
            >
              预审
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          layout="total, prev, pager, next"
          background
          @current-change="load"
        />
      </div>
    </div>

    <!-- 预审建议抽屉 -->
    <el-drawer v-model="drawer" size="560px" :with-header="false" destroy-on-close>
      <div v-if="current" class="pc-detail">
        <div class="pc-head">
          <div class="pc-title">预审建议 · {{ current.topic || '点评 #' + current.id }}</div>
          <PrecheckTag :view="currentView" show-score />
        </div>

        <template v-if="currentView">
          <div class="score-row">
            <div class="score-num mc-mono">{{ currentView.riskScore }}</div>
            <div class="score-meta">
              <b>{{ currentView.riskLevelLabel }}</b>
              <span>建议动作：{{ currentView.suggestActionLabel }}</span>
              <span class="mc-muted">
                {{ currentView.engine }} · 规则 {{ currentView.ruleVersion }}
                <template v-if="currentView.cached"> · 命中缓存</template>
              </span>
            </div>
          </div>

          <div v-if="currentView.issues?.length" class="issues">
            <div class="sec-title">命中问题（{{ currentView.issueCount }}）</div>
            <div
              v-for="(it, i) in currentView.issues"
              :key="i"
              class="issue"
              :class="it.level.toLowerCase()"
            >
              <el-tag :type="issueTagType(it.level)" size="small" effect="light">{{
                levelLabel(it.level)
              }}</el-tag>
              <div class="issue-body">
                <div class="issue-msg">{{ it.message }}</div>
                <div v-if="it.evidence" class="issue-ev">命中片段：「{{ it.evidence }}」</div>
              </div>
              <span class="issue-w mc-mono">+{{ it.weight }}</span>
            </div>
          </div>
          <div v-else class="mc-card empty-mini">未命中任何规则</div>

          <div v-if="currentView.suggestOpinion" class="op-box">
            <div class="sec-title">建议意见草稿</div>
            <div class="op-text">{{ currentView.suggestOpinion }}</div>
            <div class="mc-muted op-hint">
              仅作草稿参考，请在「审核与发布」中确认后填写，预审不会自动提交。
            </div>
          </div>
        </template>
        <div v-else class="mc-card empty-mini">暂无预审结果</div>

        <div class="raw-box">
          <div class="sec-title">点评正文</div>
          <div class="raw-text">{{ current.content }}</div>
        </div>
      </div>
    </el-drawer>

    <!-- 规则目录 -->
    <el-dialog v-model="rulesVisible" title="预审规则目录" width="640px">
      <div class="rule-meta">引擎 {{ rules.engine }} · 版本 {{ rules.version }}</div>
      <el-table :data="rules.rules || []" stripe size="small">
        <el-table-column prop="code" label="编码" width="140" />
        <el-table-column prop="label" label="规则" min-width="180" />
        <el-table-column prop="level" label="级别" width="90">
          <template #default="{ row }">{{ levelLabel(row.level) }}</template>
        </el-table-column>
        <el-table-column prop="weight" label="权重" width="80" />
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { Search, Refresh, MagicStick } from '@element-plus/icons-vue'
import PrecheckTag from '../../components/PrecheckTag.vue'
import { pendingPage } from '../../api/audit'
import { precheckOne, precheckBatch, precheckCached, precheckRules } from '../../api/precheck'
import { precheckLevelLabel } from '../../utils/status'

const loading = ref(false)
const batching = ref(false)
const busyId = ref(null)
const rows = ref([])
const total = ref(0)
const viewMap = reactive({})
const drawer = ref(false)
const current = ref(null)
const currentView = ref(null)
const rulesVisible = ref(false)
const rules = reactive({ engine: '', version: '', rules: [] })
const query = reactive({ keyword: '', page: 1, size: 10 })

const ruleMeta = computed(() => (rules.version ? `规则 ${rules.version}` : '规则引擎'))

function levelLabel(level) {
  return precheckLevelLabel(level)
}
function issueTagType(level) {
  return level === 'BLOCKER' ? 'danger' : level === 'WARN' ? 'warning' : 'info'
}

async function load() {
  loading.value = true
  try {
    const r = await pendingPage({ ...query })
    rows.value = r.records || r.list || []
    total.value = r.total || 0
    // 逐条拿缓存结果（只读，不触发计算），并发
    await Promise.all(
      rows.value.map(async (row) => {
        try {
          const v = await precheckCached(row.id)
          if (v) viewMap[row.id] = v
        } catch (e) {
          /* 单条失败不影响列表 */
        }
      })
    )
  } finally {
    loading.value = false
  }
}

function onSearch() {
  query.page = 1
  load()
}

async function openOne(row) {
  current.value = row
  drawer.value = true
  busyId.value = row.id
  try {
    const v = await precheckOne(row.id)
    currentView.value = v
    if (v) viewMap[row.id] = v
  } finally {
    busyId.value = null
  }
}

async function precheckPage() {
  if (!rows.value.length) return
  batching.value = true
  try {
    const list = await precheckBatch(rows.value.map((r) => r.id))
    ;(list || []).forEach((v) => {
      viewMap[v.commentId] = v
    })
  } finally {
    batching.value = false
  }
}

async function loadRules() {
  try {
    Object.assign(rules, await precheckRules())
  } catch (e) {
    /* 规则目录失败不阻塞主流程 */
  }
}

onMounted(() => {
  load()
  loadRules()
})
</script>

<style scoped>
.head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}
.filter-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  margin-bottom: 14px;
}
.f-search {
  width: 260px;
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
.pager {
  display: flex;
  justify-content: flex-end;
  padding: 12px;
}
.stu {
  display: flex;
  flex-direction: column;
}
.stu-name {
  font-size: 13px;
  color: var(--mc-text-1);
}
.stu-no {
  font-size: 12px;
  color: var(--mc-text-3);
}
.pc-detail {
  padding: 8px 6px;
}
.pc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 20px;
}
.pc-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--mc-text-1);
}
.score-row {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 16px;
  margin-bottom: 18px;
}
.score-num {
  font-size: 32px;
  font-weight: 700;
  line-height: 1;
  color: var(--mc-primary);
}
.score-meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}
.score-meta b {
  font-size: 16px;
  color: var(--mc-text-1);
}
.sec-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-1);
  margin: 16px 0 10px;
}
.issue {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  margin-bottom: 8px;
  border-radius: var(--mc-radius-sm);
  background: var(--mc-surface-3);
}
.issue-body {
  flex: 1;
}
.issue-msg {
  font-size: 13px;
  color: var(--mc-text-1);
}
.issue-ev {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 4px;
}
.issue-w {
  font-size: 12px;
  color: var(--mc-text-3);
}
.op-box,
.raw-box {
  padding: 14px;
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius);
  margin-top: 16px;
}
.op-text {
  font-size: 13px;
  line-height: 1.7;
  color: var(--mc-text-1);
  white-space: pre-wrap;
}
.op-hint {
  font-size: 12px;
  margin-top: 8px;
}
.raw-text {
  font-size: 13px;
  line-height: 1.8;
  color: var(--mc-text-2);
  white-space: pre-wrap;
}
.empty-mini {
  padding: 20px;
  text-align: center;
  color: var(--mc-text-3);
  font-size: 13px;
}
.rule-meta {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-bottom: 12px;
}
</style>
