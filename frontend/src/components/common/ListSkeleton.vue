<script setup lang="ts">
withDefaults(defineProps<{
  rows?: number
  variant?: 'list' | 'card' | 'table'
}>(), {
  rows: 4,
  variant: 'list',
})
</script>

<template>
  <div v-if="variant === 'card'" class="ig-skeleton-cards">
    <el-card v-for="i in rows" :key="i" shadow="never" class="ig-skeleton-card">
      <el-skeleton animated :rows="3" />
    </el-card>
  </div>
  <div v-else-if="variant === 'table'" class="ig-skeleton-table">
    <el-skeleton animated :rows="rows * 2" />
  </div>
  <div v-else class="ig-skeleton-list">
    <div v-for="i in rows" :key="i" class="ig-skeleton-row ig-card">
      <el-skeleton animated :rows="2" />
    </div>
  </div>
</template>

<style scoped>
.ig-skeleton-cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: var(--ig-sp-4);
}
.ig-skeleton-card {
  border-radius: var(--ig-radius-lg);
}
.ig-skeleton-row {
  padding: var(--ig-sp-4);
  margin-bottom: var(--ig-sp-3);
}
.ig-skeleton-table {
  padding: var(--ig-sp-4);
}
</style>
