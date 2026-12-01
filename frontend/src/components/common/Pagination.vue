<script setup lang="ts">
/**
 * 分页封装：后端 page 为 0 基，el-pagination 为 1 基，内部转换。
 * v-model:page 绑定 0 基页码；total 传 totalElements。
 */
const props = withDefaults(defineProps<{
  page: number
  size: number
  total: number
  layout?: string
}>(), {
  layout: 'total, prev, pager, next',
})

const emit = defineEmits<{
  (e: 'update:page', v: number): void
  (e: 'change', v: number): void
}>()

function onCurrentChange(v: number) {
  const zero = v - 1
  emit('update:page', zero)
  emit('change', zero)
}
</script>

<template>
  <div v-if="total > size" class="ig-pager">
    <el-pagination
      background
      :layout="layout"
      :page-size="size"
      :total="total"
      :current-page="page + 1"
      @current-change="onCurrentChange"
    />
  </div>
</template>

<style scoped>
.ig-pager {
  display: flex;
  justify-content: center;
  margin-top: var(--ig-sp-5);
}
</style>
