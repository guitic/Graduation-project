<template>
  <div class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">待反馈</div>
        <div class="mc-page-sub">这些点评还没有反馈，花几秒告诉导师是否对你有帮助</div>
      </div>
      <el-tag type="warning" effect="plain" round>{{ rows.length }} 条待反馈</el-tag>
    </div>

    <div v-loading="loading" class="read-list">
      <article v-for="c in rows" :key="c.id" class="mc-card read-card">
        <div class="date-col">
          <b class="mc-mono">{{ mdOf(c.publishedAt) }}</b>
          <span>{{ yearOf(c.publishedAt) }}</span>
        </div>
        <div class="rc-body">
          <h3 class="rc-title">{{ c.topic }}</h3>
          <div class="rc-meta">
            <span
              ><el-icon><User /></el-icon>{{ c.teacherName || '导师' }}</span
            >
            <span class="rc-term">{{ c.term }}</span>
          </div>
          <p class="rc-text">{{ c.content }}</p>
          <div class="rc-actions">
            <el-button text type="primary" size="small" @click="openDetail(c)"
              >查看并反馈</el-button
            >
          </div>
        </div>
      </article>

      <div v-if="!loading && !rows.length" class="mc-card">
        <EmptyHint
          icon="Select"
          title="全部反馈完成"
          desc="你已对收到的所有点评都给出了反馈，感谢你的参与。"
        />
      </div>
    </div>

    <!-- 反馈弹窗 -->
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
          <span
            ><el-icon><Clock /></el-icon>{{ fmtTime(detail.publishedAt) }}</span
          >
        </div>
        <!-- 与「我的点评」详情保持一致：只说流程事实，不做质量判断 -->
        <div class="db-audit-note">本点评已通过审核并发布</div>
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
        <el-button type="primary" :loading="submitting" @click="submitFb">提交反馈</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { User, Calendar, Clock, Select, CloseBold } from '@element-plus/icons-vue'
import EmptyHint from '../../components/EmptyHint.vue'
import { pageStudent, studentDetail, submitFeedback } from '../../api/comment'
import { fmtTime } from '../../utils/status'
import { useAuthStore } from '../../store/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref([])
const detailVisible = ref(false)
const detail = ref(null)
const submitting = ref(false)
const fbForm = reactive({ helpful: null, content: '' })

async function load() {
  loading.value = true
  try {
    // 拉取本人已发布点评，前端筛出尚未反馈的
    const r = await pageStudent({ page: 1, size: 200 })
    const list = r.records || []
    rows.value = list.filter((x) => x.feedbackHelpful === null || x.feedbackHelpful === undefined)
  } finally {
    loading.value = false
  }
}

function openDetail(c) {
  fbForm.helpful = null
  fbForm.content = ''
  loading.value = true
  studentDetail(c.id)
    .then((d) => {
      detail.value = d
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
    ElMessage.success('反馈已提交')
    detailVisible.value = false
    await load()
    // 反馈提交后「待反馈」角标要立刻减一，否则用户要刷新页面才看到变化
    auth.refreshPending()
  } finally {
    submitting.value = false
  }
}

function mdOf(v) {
  return v ? String(v).replace('T', ' ').slice(5, 10) : '—'
}
function yearOf(v) {
  return v ? String(v).replace('T', ' ').slice(0, 4) : ''
}

onMounted(load)
</script>

<style scoped>
.read-list {
  max-width: 880px;
}
.read-card {
  display: flex;
  gap: 18px;
  padding: 18px 20px;
  margin-bottom: 14px;
  cursor: pointer;
}
.read-card:hover {
  border-color: var(--mc-hover-border);
  box-shadow: var(--mc-shadow-hover);
}
.date-col {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  min-width: 52px;
  padding-top: 2px;
}
.date-col b {
  font-size: 16px;
  color: var(--mc-text-1);
}
.date-col span {
  font-size: 12px;
  color: var(--mc-text-3);
}
.rc-body {
  min-width: 0;
  flex: 1;
}
.rc-title {
  font-size: 16px;
  color: var(--mc-text-1);
  margin: 0 0 8px;
}
.rc-meta {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: var(--mc-text-3);
  margin-bottom: 10px;
}
.rc-meta span {
  display: flex;
  align-items: center;
  gap: 4px;
}
.rc-text {
  font-size: 13px;
  line-height: 1.7;
  color: var(--mc-text-2);
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin: 0 0 10px;
}
.rc-actions {
  display: flex;
  justify-content: flex-end;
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
.db-audit-note {
  display: inline-block;
  font-size: 12px;
  color: var(--mc-text-3);
  background: var(--mc-surface-2);
  border: 1px solid var(--mc-border-weak);
  border-radius: var(--mc-radius-sm);
  padding: 4px 10px;
  margin-bottom: 14px;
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
