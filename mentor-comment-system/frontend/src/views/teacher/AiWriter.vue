<template>
  <div class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">AI 写作助手</div>
        <div class="mc-page-sub">
          输入要点，生成点评草稿建议。AI 是编辑辅助，不替代你的判断，也不会自动提交审核
        </div>
      </div>
      <el-tag :type="aiStatus?.llmAvailable ? 'success' : 'info'" effect="plain" round>
        {{ aiStatus?.llmAvailable ? '大模型可用' : '规则生成模式' }}
      </el-tag>
    </div>

    <div class="writer-grid">
      <!-- 输入 -->
      <div class="mc-card form-card">
        <div class="sec-title">写作要点</div>
        <el-form label-position="top">
          <el-form-item label="指导主题">
            <el-input v-model="form.topic" placeholder="如：期中学习与职业规划" maxlength="60" />
          </el-form-item>
          <el-form-item label="学生情况 / 你想表达的重点">
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="8"
              maxlength="1200"
              show-word-limit
              resize="none"
              placeholder="例如：本学期学习态度认真，高数进步明显，但英语投入不足；建议加强口语练习，期末目标进入前 30%。"
            />
          </el-form-item>
        </el-form>
        <el-button
          type="primary"
          :icon="MagicStick"
          :loading="generating"
          :disabled="!canGenerate"
          @click="generate"
        >
          {{ aiStatus?.llmAvailable ? 'AI 生成建议' : '规则生成建议' }}
        </el-button>
        <div class="mc-muted hint">无 Key 时自动回落到规则模板，功能完整可用</div>
      </div>

      <!-- 输出 -->
      <div class="mc-card result-card">
        <div class="sec-head">
          <span class="sec-title">生成结果</span>
          <el-button v-if="result" text :icon="CopyDocument" @click="copy">复制</el-button>
        </div>
        <div v-if="result" class="result-body">
          <div v-if="result.summary" class="res-block">
            <div class="res-label">摘要建议</div>
            <div class="res-text">{{ result.summary }}</div>
          </div>
          <div v-if="result.suggestions?.length" class="res-block">
            <div class="res-label">改进建议</div>
            <ul class="res-list">
              <li v-for="(s, i) in result.suggestions" :key="i">{{ s }}</li>
            </ul>
          </div>
          <div class="source-tag">
            来源：{{ result.source === 'LLM' ? '大模型 · ' + (result.model || '') : '规则引擎' }}
            <template v-if="result.sentimentLabel">
              · 情感倾向：{{ sentimentText(result.sentimentLabel) }}</template
            >
          </div>
          <div v-if="result.fallbackReason" class="fallback">
            降级原因：{{ result.fallbackReason }}
          </div>
        </div>
        <div v-else class="placeholder">
          <el-icon><MagicStick /></el-icon>
          <div>填写左侧要点后点击生成</div>
          <div class="mc-muted">生成内容可复制到「我的点评」中继续编辑</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { MagicStick, CopyDocument } from '@element-plus/icons-vue'
import { summary, status } from '../../api/ai'

const form = reactive({ topic: '', content: '' })
const aiStatus = ref(null)
const result = ref(null)
const generating = ref(false)
const canGenerate = computed(() => !!form.content.trim())

async function generate() {
  generating.value = true
  try {
    result.value = await summary({ content: form.content, topic: form.topic })
  } catch (e) {
    ElMessage.error('生成失败，请稍后重试')
  } finally {
    generating.value = false
  }
}

function textOfResult() {
  if (!result.value) return ''
  const r = result.value
  const parts = []
  if (r.summary) parts.push(r.summary)
  if (r.suggestions?.length) parts.push(...r.suggestions)
  return parts.join('\n')
}

function sentimentText(label) {
  return { POSITIVE: '正向', NEUTRAL: '中性', NEGATIVE: '负向' }[label] || label
}

async function copy() {
  const text = textOfResult()
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制到剪贴板')
  } catch (e) {
    ElMessage.warning('复制失败，请手动选择文本')
  }
}

onMounted(async () => {
  try {
    aiStatus.value = await status()
  } catch (e) {
    /* ignore */
  }
})
</script>

<style scoped>
.writer-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.form-card,
.result-card {
  padding: 20px;
}
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
}
.sec-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.hint {
  font-size: 12px;
  margin-top: 10px;
}
.result-body {
  min-height: 260px;
}
.res-block {
  margin-bottom: 18px;
}
.res-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--mc-primary);
  margin-bottom: 6px;
}
.res-text {
  font-size: 13px;
  line-height: 1.8;
  color: var(--mc-text-1);
  white-space: pre-wrap;
}
.res-list {
  margin: 0;
  padding-left: 18px;
}
.res-list li {
  font-size: 13px;
  line-height: 1.8;
  color: var(--mc-text-1);
}
.source-tag {
  display: inline-block;
  font-size: 12px;
  color: var(--mc-text-3);
  padding: 4px 10px;
  background: var(--mc-surface-3);
  border-radius: var(--mc-radius-pill);
  margin-top: 8px;
}
.fallback {
  font-size: 12px;
  color: var(--mc-warn-text, var(--mc-text-3));
  margin-top: 8px;
}
.placeholder {
  min-height: 260px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--mc-text-3);
  font-size: 13px;
  text-align: center;
}
.placeholder .el-icon {
  font-size: var(--icon-lg);
  color: var(--mc-text-4);
}
.placeholder .mc-muted {
  font-size: 12px;
}
@media (max-width: 1100px) {
  .writer-grid {
    grid-template-columns: 1fr;
  }
}
</style>
