<script setup lang="ts">
import { computed } from 'vue'
import { formatMoney, formatSignedMoney } from '@/utils/format'

const props = withDefaults(defineProps<{
  value: number | string | null | undefined
  /** 收支方向：IN 绿色带+，OUT 红色带- */
  direction?: 'IN' | 'OUT' | null
  /** 强调色（琥珀，用于余额/预算等关键金额） */
  accent?: boolean
  /** 不显示货币符号 */
  bare?: boolean
  size?: 'sm' | 'md' | 'lg'
}>(), {
  direction: null,
  accent: false,
  bare: false,
  size: 'md',
})

const cls = computed(() => {
  if (props.direction === 'IN') return 'ig-money--in'
  if (props.direction === 'OUT') return 'ig-money--out'
  if (props.accent) return 'ig-money--accent'
  return ''
})

const text = computed(() => {
  if (props.direction) {
    const num = typeof props.value === 'string' ? Number(props.value) : (props.value ?? 0)
    return formatSignedMoney(num, props.direction)
  }
  return formatMoney(props.value as number, !props.bare)
})
</script>

<template>
  <span class="ig-money" :class="[cls, `is-${size}`]">{{ text }}</span>
</template>

<style scoped>
.ig-money.is-sm { font-size: var(--ig-fs-sm); }
.ig-money.is-md { font-size: var(--ig-fs-base); }
.ig-money.is-lg { font-size: var(--ig-fs-xl); font-weight: 700; }
.ig-money--in, .ig-money--out { font-weight: 600; }
</style>
