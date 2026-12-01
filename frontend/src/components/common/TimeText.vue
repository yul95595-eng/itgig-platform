<script setup lang="ts">
import { computed } from 'vue'
import { absoluteOf, fromNow } from '@/utils/format'

const props = defineProps<{ value: string | null | undefined }>()

const rel = computed(() => fromNow(props.value))
const abs = computed(() => absoluteOf(props.value))
</script>

<template>
  <el-tooltip v-if="value" :content="abs" placement="top">
    <span class="ig-time-text">{{ rel }}</span>
  </el-tooltip>
  <span v-else class="ig-time-text">-</span>
</template>

<style scoped>
.ig-time-text {
  color: var(--ig-ink-400);
  font-size: var(--ig-fs-sm);
  white-space: nowrap;
}
</style>
