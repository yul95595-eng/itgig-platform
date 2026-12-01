<script setup lang="ts">
defineProps<{
  text?: string
  hint?: string
  icon?: string
}>()
</script>

<template>
  <div class="ig-empty">
    <div class="ig-empty__icon">
      <el-icon :size="26"><component :is="icon || 'Inbox'" /></el-icon>
    </div>
    <div class="ig-empty__title">{{ text || '暂无数据' }}</div>
    <div v-if="hint" class="ig-empty__hint">{{ hint }}</div>
    <div v-if="$slots.action" style="margin-top: var(--ig-sp-4)">
      <slot name="action" />
    </div>
  </div>
</template>
