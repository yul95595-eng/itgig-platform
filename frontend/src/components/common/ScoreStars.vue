<script setup lang="ts">
import { computed } from 'vue'
import { num } from '@/utils/format'

const props = withDefaults(defineProps<{
  value: number | string | null | undefined
  count?: number | null
  size?: number
}>(), {
  size: 15,
})

// 后端 BigDecimal 被序列化成字符串，el-rate 的 model-value 只认 number，
// 所以在组件入口归一化一次，模板里只用 score。
const score = computed<number | null>(() => {
  if (props.value === null || props.value === undefined || props.value === '') return null
  const n = num(props.value, NaN)
  return Number.isNaN(n) ? null : n
})
</script>

<template>
  <span class="ig-score">
    <el-rate
      v-if="score !== null"
      :model-value="score"
      disabled
      allow-half
      :size="size"
      score-template="{value}"
    />
    <span v-else class="ig-score__none">暂无评分</span>
    <span v-if="score !== null" class="ig-score__num">{{ score.toFixed(1) }}</span>
    <span v-if="count !== null && count !== undefined" class="ig-score__count">（{{ count }} 条）</span>
  </span>
</template>

<style scoped>
.ig-score {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.ig-score__num {
  font-weight: 700;
  color: var(--ig-accent-deep);
  font-size: var(--ig-fs-sm);
}
.ig-score__count,
.ig-score__none {
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-xs);
}
</style>
