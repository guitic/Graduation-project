<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">我的反馈</div>
        <div class="mc-page-sub">你已提交的点评反馈记录，可随时修改。反馈不进入任何统计或排名</div>
      </div>
      <el-tag type="success" effect="plain" round>{{ rows.length }} 条已反馈</el-tag>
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
    </div>

    <div class="fb-list">
      <div v-for="c in rows" :key="c.id" class="mc-card fb-card">
        <div class="fb-card-head">
          <div>
            <b class="fb-topic">{{ c.topic }}</b>
            <div class="fb-meta mc-muted">{{ c.teacherName }} · {{ c.term }}</div>
          </div>
          <el-tag
            :type="c.feedbackHelpful === 1 ? 'success' : 'warning'"
            size="small"
            effect="light"
          >
            {{ c.feedbackHelpful === 1 ? '有帮助' : '帮助不大' }}
          </el-tag>
        </div>
        <div class="fb-card-body">
          <div class="fb-label">我的补充说明</div>
          <div class="fb-text">{{ fbContent[c.id] || '（未填写补充说明）' }}</div>
        </div>
        <div class="fb-card-foot">
          <span class="mc-muted">{{ fbTime[c.id] || '' }}</span>
          <el-button text type="primary" size="small" @click="openDetail(c)">查看 / 修改</el-button>
        </div>
      </div>

      <div v-if="!loading && !rows.length" class="mc-card">
        <EmptyHint
          icon="ChatDotSquare"
          title="还没有反馈记录"
          desc="收到点评并给出反馈后，记录会显示在这里。"
        />
      </div>
    </div>

    <!-- 反馈弹窗（可修改） -->
    <el-dialog v-model="detailVisible" width="600px" destroy-on-close>
      <template #header
        ><div class="dlg-title">{{ detail?.topic }}</div></template
      >
      <div v-if="detail" class="detail-body">
        <div class="db-meta">
          <span
            ><el-icon><User /></el-icon>{{ detail.teacherName }}</span
          >
          <span
            ><el-icon><Calendar /></el-icon>{{ detail.term }}</span
          >
        </div>
        <div class="db-content">{{ detail.content }}</div>
        <section class="fb-block">
          <div class="fb-head">
            <span class="fb-title">这条点评对你有帮助吗？</span>
            <span class="fb-note">仅用于了解点评是否有帮助，不作为对导师的评价</span>
          </div>
          <div class="fb-choices">
            <button
              type="button"
              :class="['fb-choice', { on: fbForm.helpful === 1 }]"
              @click="fbForm.helpful = 1"
            >
              <el-icon><Select /></el-icon>有帮助
            </button>
            <button
              type="button"
              :class="['fb-choice', { on: fbForm.helpful === 0 }]"
              @click="fbForm.helpful = 0"
            >
              <el-icon><CloseBold /></el-icon>帮助不大
            </button>
          </div>
          <el-input
            v-model="fbForm.content"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            resize="none"
            placeholder="想补充说明或提问（选填）"
          />
        </section>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitFb">保存修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { User, Calendar, Select, CloseBold } from '@element-plus/icons-vue'
import EmptyHint from '../../components/EmptyHint.vue'
import { pageStudent, studentDetail, submitFeedback } from '../../api/comment'
import { fmtTime } from '../../utils/status'

const loading = ref(false)
const rows = ref([])
const fbContent = reactive({})
const fbTime = reactive({})
const detailVisible = ref(false)
const detail = ref(null)
const submitting = ref(false)
const fbForm = reactive({ helpful: null, content: '' })

const helpfulCount = computed(() => rows.value.filter((r) => r.feedbackHelpful === 1).length)
const notHelpfulCount = computed(() => rows.value.filter((r) => r.feedbackHelpful === 0).length)

async function load() {
  loading.value = true
  try {
    const r = await pageStudent({ page: 1, size: 200 })
    const list = r.records || []
    rows.value = list.filter((x) => x.feedbackHelpful !== null && x.feedbackHelpful !== undefined)
    await Promise.all(
      rows.value.map(async (row) => {
        try {
          const d = await studentDetail(row.id)
          const fb = d?.myFeedback
          if (fb?.content) fbContent[row.id] = fb.content
          if (fb?.createdAt) fbTime[row.id] = '反馈于 ' + fmtTime(fb.createdAt)
        } catch (e) {
          /* ignore */
        }
      })
    )
  } finally {
    loading.value = false
  }
}

function openDetail(c) {
  fbForm.helpful = c.feedbackHelpful === 1 ? 1 : 0
  fbForm.content = fbContent[c.id] || ''
  loading.value = true
  studentDetail(c.id)
    .then((d) => {
      detail.value = d
      fbForm.helpful = d?.myFeedback?.helpful
      fbForm.content = d?.myFeedback?.content || ''
      detailVisible.value = true
    })
    .finally(() => {
      loading.value = false
    })
}

async function submitFb() {
  if (fbForm.helpful === null) {
    ElMessage.warning('请选择这条点评是否对你有帮助')
    return
  }
  submitting.value = true
  try {
    await submitFeedback(detail.value.id, {
      helpful: fbForm.helpful === 1,
      content: fbForm.content || null
    })
    ElMessage.success('反馈已更新')
    detailVisible.value = false
    await load()
  } finally {
    submitting.value = false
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
.fb-list {
  max-width: 900px;
}
.fb-card {
  padding: 18px 20px;
  margin-bottom: 14px;
}
.fb-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.fb-topic {
  font-size: 16px;
  color: var(--mc-text-1);
}
.fb-meta {
  font-size: 12px;
  margin-top: 4px;
}
.fb-card-body {
  padding: 14px 0;
}
.fb-label {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-bottom: 4px;
}
.fb-text {
  font-size: 13px;
  line-height: 1.7;
  color: var(--mc-text-2);
}
.fb-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px solid var(--mc-border-weak);
  font-size: 12px;
}
.dlg-title {
  font-size: 16px;
  font-weight: 600;
}
.detail-body {
  padding: 4px 0;
}
.db-meta {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: var(--mc-text-3);
  margin-bottom: 14px;
}
.db-meta span {
  display: flex;
  align-items: center;
  gap: 4px;
}
.db-content {
  font-size: 14px;
  line-height: 1.9;
  color: var(--mc-text-1);
  white-space: pre-wrap;
  padding: 16px;
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius-sm);
}
.fb-block {
  margin-top: 20px;
}
.fb-head {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 12px;
}
.fb-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
}
.fb-note {
  font-size: 12px;
  color: var(--mc-text-3);
}
.fb-choices {
  display: flex;
  gap: 10px;
  margin-bottom: 12px;
}
.fb-choice {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 12px;
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius-sm);
  background: var(--mc-card);
  cursor: pointer;
  font: inherit;
  font-size: 13px;
  color: var(--mc-text-2);
}
.fb-choice.on {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
  background: var(--mc-primary-weak);
}
</style>
