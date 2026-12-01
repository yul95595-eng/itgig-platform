<script setup lang="ts">
import type { TagType } from '@/utils/labels'

withDefaults(defineProps<{
  label: string
  type?: TagType
  size?: 'large' | 'default' | 'small'
  dot?: boolean
}>(), {
  type: 'info',
  size: 'default',
  dot: false,
})
</script>

<template>
  <el-tag :type="type === 'primary' ? 'success' : type" :size="size" effect="light" round :class="{ 'is-primary': type === 'primary' }">
    <span v-if="dot" class="ig-dot" />{{ label }}
  </el-tag>
</template>

<style scoped>
.is-primary {
  --el-tag-bg-color: var(--ig-jade-50);
  --el-tag-border-color: var(--ig-jade-200);
  --el-tag-text-color: var(--ig-jade-700);
}
.ig-dot {
  margin-right: 5px;
}
</style>
