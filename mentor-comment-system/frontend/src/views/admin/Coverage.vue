<template>
  <div class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">点评覆盖率</div>
        <div class="mc-page-sub">
          谁该写而没写 —— 前面几页管的是「已经发生的点评」，这一页管「该发生而没发生的」
        </div>
      </div>
      <div class="head-actions">
        <el-select
          v-model="term"
          placeholder="全部学期"
          clearable
          size="small"
          style="width: 168px"
          @change="load"
        >
          <el-option v-for="t in termOptions" :key="t" :label="t" :value="t" />
        </el-select>
        <el-button size="small" :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>

    <!-- 汇总：四个数字先回答"整体差多少"，再让表格回答"差在谁身上" -->
    <div class="cov-cards">
      <div class="mc-card cov-card">
        <div class="cov-label">应写</div>
        <div class="cov-value">{{ data.totalShould }}</div>
        <div class="cov-foot">活跃指导关系数</div>
      </div>
      <div class="mc-card cov-card">
        <div class="cov-label">已写</div>
        <div class="cov-value ok">{{ data.totalDone }}</div>
        <div class="cov-foot">已提交及以上</div>
      </div>
      <div class="mc-card cov-card">
        <div class="cov-label">未写</div>
        <div class="cov-value" :class="{ warn: data.totalMissing > 0 }">
          {{ data.totalMissing }}
        </div>
        <div class="cov-foot">需要催办</div>
      </div>
      <div class="mc-card cov-card">
        <div class="cov-label">总覆盖率</div>
        <div class="cov-value">{{ rateText(data.rate) }}</div>
        <div class="cov-foot">{{ data.term || '全部学期' }}</div>
      </div>
    </div>

    <div class="mc-card table-card">
      <div class="panel-head">
        <span>
          按导师
          <span class="panel-count">{{ data.rows.length }} 位</span>
        </span>
        <span class="panel-hint">覆盖率低的排在前面</span>
      </div>

      <EmptyHint
        v-if="!loading && !data.rows.length"
        title="暂无指导关系"
        desc="先在「师生管理」里为导师分配学生，这里才有可统计的分母"
      />
      <!--
        全覆盖时给一条正面提示，而不是让用户面对一张全是 100% 的表去自己找结论。
        想演示"催办"场景，把学期切到一个还没有点评的学期即可（那时所有导师覆盖率都是 0%）。
      -->
      <div v-if="!loading && data.rows.length && data.totalMissing === 0" class="all-clear">
        <el-icon><CircleCheck /></el-icon>
        当前范围内已全部覆盖 —— 每位导师都给自己指导的学生写了点评
      </div>
      <el-table
        v-if="loading || data.rows.length"
        v-loading="loading"
        :data="data.rows"
        size="small"
        row-key="teacherId"
      >
        <el-table-column label="导师" min-width="170">
          <template #default="{ row }">
            <span class="t-name">{{ row.teacherName }}</span>
            <span class="t-no">{{ row.teacherNo }}</span>
            <el-tag v-if="row.teacherStatus === 0" type="info" size="small" effect="plain">
              已停用
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="should" label="应写" width="76" align="right" />
        <el-table-column prop="done" label="已写" width="76" align="right" />
        <el-table-column label="未写" width="76" align="right">
          <template #default="{ row }">
            <span :class="{ 'miss-num': row.missing > 0 }">{{ row.missing }}</span>
          </template>
        </el-table-column>
        <el-table-column label="覆盖率" width="170">
          <template #default="{ row }">
            <div class="rate-cell">
              <el-progress
                :percentage="percent(row.rate)"
                :stroke-width="8"
                :color="barColor(row.rate)"
                :show-text="false"
              />
              <span class="rate-text">{{ rateText(row.rate) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="未写学生" min-width="220">
          <template #default="{ row }">
            <span v-if="!row.missingStudents?.length" class="muted">—</span>
            <template v-else>
              <el-tag
                v-for="n in row.missingStudents.slice(0, 4)"
                :key="n"
                size="small"
                type="info"
                effect="plain"
                class="stu-tag"
              >
                {{ n }}
              </el-tag>
              <el-tag v-if="row.missingStudents.length > 4" size="small" effect="plain">
                +{{ row.missingStudents.length - 4 }}
              </el-tag>
            </template>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="mc-card note-card">
      <div class="note-title">口径说明</div>
      <ul class="note-list">
        <li>{{ data.scopeNote || '分母为当前活跃指导关系数，分子为已提交及以上的点评。' }}</li>
        <li>
          本页不提供「按历史学期回溯」的覆盖率——指导关系表没有记录生效学期，解绑也是物理删除，
          过去学期该写几个人无从还原。
        </li>
        <li>
          已停用的导师仍会列出（排在最后）：他名下若还有未解绑的学生，这些学生同样需要有人写点评；
          把他们过滤掉会让人凭空消失。
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import EmptyHint from '../../components/EmptyHint.vue'
import { coverage } from '../../api/report'
import { terms as termsApi } from '../../api/person'

const loading = ref(false)
const term = ref('')
const termOptions = ref([])
const data = reactive({
  term: null,
  scopeNote: '',
  totalShould: 0,
  totalDone: 0,
  totalMissing: 0,
  rate: null,
  rows: []
})

function percent(rate) {
  if (rate == null) return 0
  return Math.round(rate * 100)
}

function rateText(rate) {
  if (rate == null) return '—'
  return `${Math.round(rate * 100)}%`
}

/**
 * 达标度配色。
 *
 * 这三个令牌（--mc-success / --mc-warning / --mc-danger）定义在 index.css 的 :root，
 * 值指向状态色，暗色主题下自动跟随。
 *
 * 刻意不写 `var(--x, #hex)` 兜底：兜底色会让变量改名后静默失效，
 * 界面看着"还行"但其实已经脱离主题，暗色下才暴露。宁可让它解析失败被看见。
 */
function barColor(rate) {
  if (rate == null) return 'var(--mc-text-3)'
  if (rate >= 0.9) return 'var(--mc-success)'
  if (rate >= 0.6) return 'var(--mc-warning)'
  return 'var(--mc-danger)'
}

async function load() {
  loading.value = true
  try {
    const r = await coverage(term.value ? { term: term.value } : {})
    Object.assign(data, {
      term: r?.term ?? null,
      scopeNote: r?.scopeNote || '',
      totalShould: r?.totalShould ?? 0,
      totalDone: r?.totalDone ?? 0,
      totalMissing: r?.totalMissing ?? 0,
      rate: r?.rate ?? null,
      rows: r?.rows || []
    })
  } catch (e) {
    /* 错误提示由请求层统一处理 */
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    termOptions.value = (await termsApi()) || []
  } catch (e) {
    /* 学期选项失败不阻塞主表 */
  }
  load()
})
</script>

<style scoped>
.head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}
.cov-cards {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin-bottom: 16px;
}
.cov-card {
  padding: 16px 18px;
}
.cov-label {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-bottom: 6px;
}
.cov-value {
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
  color: var(--mc-text-1);
  font-variant-numeric: tabular-nums;
}
.cov-value.ok {
  color: var(--mc-success);
}
.cov-value.warn {
  color: var(--mc-danger);
}
.cov-foot {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 4px;
}
.table-card {
  padding: 0;
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 18px;
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-1);
  border-bottom: 1px solid var(--mc-border-weak);
}
.panel-count {
  font-size: 12px;
  font-weight: 400;
  color: var(--mc-text-3);
  margin-left: 6px;
}
.panel-hint {
  font-size: 12px;
  font-weight: 400;
  color: var(--mc-text-3);
}
.t-name {
  font-weight: 500;
  color: var(--mc-text-1);
}
.t-no {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-left: 8px;
}
.miss-num {
  color: var(--mc-danger);
  font-weight: 600;
}
.rate-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.rate-cell :deep(.el-progress) {
  flex: 1;
  min-width: 70px;
}
.rate-text {
  font-size: 12px;
  color: var(--mc-text-3);
  width: 38px;
  text-align: right;
  font-variant-numeric: tabular-nums;
}
.stu-tag {
  margin-right: 4px;
}
.all-clear {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 16px 18px;
  padding: 12px 14px;
  font-size: 13px;
  color: var(--mc-success);
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius-sm);
}
.muted {
  color: var(--mc-text-3);
}
.note-card {
  margin-top: 16px;
}
.note-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-1);
  margin-bottom: 8px;
}
.note-list {
  margin: 0;
  padding-left: 18px;
  font-size: 12px;
  line-height: 1.8;
  color: var(--mc-text-3);
}

@media (max-width: 1100px) {
  .cov-cards {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
