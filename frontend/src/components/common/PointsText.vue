<script setup lang="ts">
import { computed } from 'vue'
import { usePointStore } from '@/stores/point'
import { formatPoints, formatSignedPoints } from '@/utils/format'

/* ------------------------------------------------------------------
 * 资源点展示（SPEC §11.6）：主展示「1,200 点」，次级灰字「≈ ¥120.00」。
 * 取代 MoneyText 成为站内所有金额/价格展示的统一出口。
 * ------------------------------------------------------------------ */

const props = withDefaults(defineProps<{
  /** 资源点数值（后端金额字段一律为点数） */
  value: number | string | null | undefined
  /** 收支方向：IN 绿色带+，OUT 红色带- */
  direction?: 'IN' | 'OUT' | null
  /** 强调色（琥珀，用于余额/预算等关键数值） */
  accent?: boolean
  /** 是否展示人民币换算参考值 */
  showCny?: boolean
  size?: 'sm' | 'md' | 'lg'
}>(), {
  direction: null,
  accent: false,
  showCny: true,
  size: 'md',
})

const point = usePointStore()

const num = computed<number | null>(() => {
  if (props.value === null || props.value === undefined || props.value === '') return null
  const n = typeof props.value === 'string' ? Number(props.value) : props.value
  return Number.isNaN(n) ? null : n
})

const main = computed(() => {
  if (num.value === null) return '—'
  return props.direction ? formatSignedPoints(num.value, props.direction) : formatPoints(num.value)
})

const cls = computed(() => {
  if (props.direction === 'IN') return 'ig-money--in'
  if (props.direction === 'OUT') return 'ig-money--out'
  if (props.accent) return 'ig-money--accent'
  return ''
})

const cny = computed(() => {
  if (num.value === null || !props.showCny) return ''
  if (num.value === 0) return ''
  return `≈ ${point.cnyText(Math.abs(num.value))}`
})
</script>

<template>
  <span class="ig-money pt" :class="`is-${size}`">
    <span :class="['pt__val', cls]">{{ main }}</span>
    <span v-if="cny" class="pt__cny">{{ cny }}</span>
  </span>
</template>

<style scoped>
.pt {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  white-space: nowrap;
}
.pt__val {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--ig-ink-800);
}
.pt__cny {
  font-size: var(--ig-fs-xs);
  font-weight: 400;
  color: var(--ig-ink-400);
}
.pt.is-sm .pt__val { font-size: var(--ig-fs-sm); }
.pt.is-md .pt__val { font-size: var(--ig-fs-base); }
.pt.is-lg .pt__val { font-size: var(--ig-fs-xl); font-weight: 700; }
</style>
