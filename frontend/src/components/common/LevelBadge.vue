<script setup lang="ts">
withDefaults(defineProps<{
  level: number | null | undefined
  name?: string | null
  size?: 'small' | 'default'
}>(), {
  size: 'default',
})
</script>

<template>
  <span v-if="level" class="ig-level-badge" :class="{ 'is-small': size === 'small' }">
    Lv{{ level }}<template v-if="name"> · {{ name }}</template>
  </span>
  <span v-else class="ig-level-badge is-muted">未定级</span>
</template>

<style scoped>
.is-small {
  font-size: 11px;
  padding: 1px 7px;
}
.is-muted {
  background: var(--ig-ink-100);
  color: var(--ig-ink-400);
}
</style>
