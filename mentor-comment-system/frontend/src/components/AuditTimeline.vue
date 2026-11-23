<template>
  <div class="audit-timeline">
    <el-timeline v-if="timeline && timeline.length">
      <el-timeline-item
        v-for="a in timeline"
        :key="a.id"
        :timestamp="fmtTime(a.auditAt)"
        placement="top"
        :type="actionMeta(a.actionType, a.resultLabel).type"
        :hollow="a.actionType === 'SUBMIT'"
      >
        <div class="tl-head">
          <span class="tl-title">{{ actionMeta(a.actionType, a.resultLabel).label }}</span>
          <span v-if="a.round" class="tl-round">第 {{ a.round }} 轮</span>
          <span class="tl-who">{{ a.auditorName || '—' }}</span>
        </div>
        <div v-if="a.opinion" class="tl-opinion">
          <el-icon class="q"><ChatLineSquare /></el-icon>
          <span>{{ a.opinion }}</span>
        </div>
        <el-collapse v-if="a.beforeContent" class="tl-before">
          <el-collapse-item :title="'查看审核时的内容快照'">
            <div class="before-content">{{ a.beforeContent }}</div>
          </el-collapse-item>
        </el-collapse>
      </el-timeline-item>
    </el-timeline>
    <EmptyHint
      v-else
      compact
      icon="ChatLineSquare"
      title="暂无审核记录"
      desc="导师提交后，每一次通过 / 退回 / 驳回都会在这里留下带意见的事件流"
    />
  </div>
</template>

<script setup>
import { computed } from 'vue'
import EmptyHint from './EmptyHint.vue'
import { actionMeta, fmtTime } from '../utils/status'

const props = defineProps({
  audits: { type: Array, default: () => [] },
  /**
   * 提交时间。用于给「修复前的老点评」补一个只读的提交节点：
   * 那些点评的 comment_audit 里没有 SUBMIT 事件（当时三条提交路径都不写事件），
   * 时间线第一条直接是「审核通过」，看起来像没提交就进了审核。
   * 补节点只是渲染层兜底，不往 comment_audit 回填伪造数据。
   */
  submitAt: { type: String, default: '' },
  /** 提交人（导师）姓名，配合 submitAt 使用 */
  submitterName: { type: String, default: '' }
})

const timeline = computed(() => {
  const list = props.audits || []
  if (!props.submitAt || list.some((a) => a.actionType === 'SUBMIT')) {
    return list
  }
  return [
    {
      id: '__virtual_submit__',
      actionType: 'SUBMIT',
      resultLabel: '提交审核',
      round: 1,
      auditAt: props.submitAt,
      auditorName: props.submitterName,
      opinion: null,
      beforeContent: null,
      virtual: true
    },
    ...list
  ]
})
</script>

<style scoped>
.audit-timeline {
  padding-top: 6px;
}
.tl-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.tl-title {
  font-weight: 600;
  font-size: 13px;
  color: var(--mc-text-1);
}
.tl-round {
  font-size: 12px;
  color: var(--mc-text-3);
  background: var(--mc-bg);
  padding: 1px 7px;
  border-radius: var(--mc-radius-sm);
}
.tl-who {
  font-size: 12px;
  color: var(--mc-text-3);
}
.tl-opinion {
  margin-top: 8px;
  display: flex;
  gap: 7px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--mc-text-2);
  background: var(--mc-surface-2);
  border: 1px solid var(--mc-border-weak);
  border-radius: var(--mc-radius-sm);
  padding: 9px 12px;
}
.tl-opinion .q {
  color: var(--mc-primary);
  margin-top: 3px;
  flex-shrink: 0;
}
.tl-before {
  margin-top: 6px;
  border: none;
}
.tl-before :deep(.el-collapse-item__header) {
  font-size: 12px;
  color: var(--mc-text-3);
  height: 30px;
  border-bottom: none;
}
.tl-before :deep(.el-collapse-item__wrap) {
  border-bottom: none;
}
.before-content {
  font-size: 12px;
  line-height: 1.7;
  color: var(--mc-text-3);
  white-space: pre-wrap;
  background: var(--mc-surface-3);
  border-radius: var(--mc-radius-sm);
  padding: 10px 12px;
}
</style>
