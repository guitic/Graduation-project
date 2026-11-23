<template>
  <!--
    骨架块。
    首屏用结构占位替代中央转圈：转圈只说明"在等"，骨架说明"将要出现什么、占多大"，
    内容到位后原地替换，不产生布局跳变。
    只在首次加载用；切换筛选时已有数据，用 v-loading 的轻遮罩更合适，否则每次筛选都整块重画。
  -->
  <div class="sk" :style="style" aria-hidden="true" />
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  /** 宽度：任意 CSS 长度，默认撑满 */
  width: { type: String, default: '100%' },
  /** 高度：任意 CSS 长度 */
  height: { type: String, default: '14px' },
  /** 圆角：默认跟小圆角令牌一致，文字条视觉上更像"一行字" */
  radius: { type: String, default: 'var(--mc-radius-sm)' }
})

const style = computed(() => ({
  width: props.width,
  height: props.height,
  borderRadius: props.radius
}))
</script>

<style scoped>
.sk {
  background: var(--mc-surface-3);
  animation: sk-pulse 1.4s ease-in-out infinite;
}
@keyframes sk-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.55;
  }
}
/* 系统开了「减少动态效果」就不要再呼吸，静态灰块同样能表达占位 */
@media (prefers-reduced-motion: reduce) {
  .sk {
    animation: none;
  }
}
</style>
