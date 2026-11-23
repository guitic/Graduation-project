import { ref, onMounted, onBeforeUnmount } from 'vue'

/**
 * 表格可视高度。
 *
 * 为什么要算：el-table 只有设了 height / max-height 才会固定表头。
 * 全站 10 张表原来都没设，20 行以上滚到中部就看不到列名，只能靠记忆对列。
 *
 * 为什么用 height 而不是 max-height：
 * max-height 在数据少时表格高度会塌陷，空态容器跟着缩，看起来像没加载完；
 * 固定 height 让空态也有稳定容器，配合 EmptyHint 居中正好。
 *
 * @param {number} offset 顶栏 + 页头 + 筛选 + 分页等固定占位，默认 256
 * @param {number} min    下限，避免小窗口把表格压到不可用
 */
export function useTableHeight(offset = 256, min = 320) {
  const height = ref(min)

  function calc() {
    height.value = Math.max(min, window.innerHeight - offset)
  }

  onMounted(() => {
    calc()
    window.addEventListener('resize', calc)
  })
  onBeforeUnmount(() => {
    window.removeEventListener('resize', calc)
  })

  return height
}
