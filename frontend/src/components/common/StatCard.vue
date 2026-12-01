<script setup lang="ts">
withDefaults(defineProps<{
  label: string
  value: string | number
  sub?: string
  icon?: string
  tone?: 'jade' | 'amber' | 'red' | 'blue' | 'ink'
}>(), {
  tone: 'jade',
})
</script>

<template>
  <div class="ig-stat" :class="`is-${tone}`">
    <div class="ig-stat__icon">
      <el-icon :size="18"><component :is="icon || 'DataLine'" /></el-icon>
    </div>
    <div class="ig-stat__body">
      <p class="ig-stat__label">{{ label }}</p>
      <p class="ig-stat__value">{{ value }}</p>
      <p v-if="sub" class="ig-stat__sub">{{ sub }}</p>
    </div>
  </div>
</template>

<style scoped>
.ig-stat {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-3);
  background: var(--ig-card);
  border: 1px solid var(--ig-ink-100);
  border-radius: var(--ig-radius-lg);
  padding: var(--ig-sp-4);
  box-shadow: var(--ig-shadow-xs);
}
.ig-stat__icon {
  width: 40px;
  height: 40px;
  border-radius: var(--ig-radius);
  display: grid;
  place-items: center;
  flex: none;
}
.is-jade .ig-stat__icon { background: var(--ig-jade-50); color: var(--ig-jade-600); }
.is-amber .ig-stat__icon { background: rgba(217, 142, 43, 0.12); color: var(--ig-warning-700); }
.is-red .ig-stat__icon { background: rgba(210, 84, 75, 0.10); color: var(--ig-danger-700); }
.is-blue .ig-stat__icon { background: rgba(91, 124, 153, 0.12); color: var(--ig-info-700); }
.is-ink .ig-stat__icon { background: var(--ig-ink-100); color: var(--ig-ink-600); }
.ig-stat__label {
  margin: 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.ig-stat__value {
  margin: 2px 0 0;
  font-size: var(--ig-fs-xl);
  font-weight: 800;
  color: var(--ig-ink-800);
  line-height: 1.2;
}
.ig-stat__sub {
  margin: 2px 0 0;
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
</style>
