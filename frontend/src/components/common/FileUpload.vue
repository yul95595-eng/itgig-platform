<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { uploadFile } from '@/api/files'

/**
 * 文件上传：v-model 绑定 string[]（文件 URL 列表）。
 * 走 /api/files，multipart 字段名固定 file（后端锁死）。
 */
const props = withDefaults(defineProps<{
  modelValue: string[]
  multiple?: boolean
  tip?: string
}>(), {
  multiple: true,
  tip: '支持常见格式，单个不超过 10MB',
})

const emit = defineEmits<{ (e: 'update:modelValue', v: string[]): void }>()

const uploading = ref(false)

async function customUpload(opt: UploadRequestOptions) {
  const file = opt.file as File
  uploading.value = true
  try {
    const res = await uploadFile(file)
    emit('update:modelValue', [...props.modelValue, res.url])
    ElMessage.success('上传成功')
  } catch {
    /* 拦截器已提示 */
  } finally {
    uploading.value = false
  }
}

function removeAt(idx: number) {
  const next = [...props.modelValue]
  next.splice(idx, 1)
  emit('update:modelValue', next)
}
</script>

<template>
  <div class="ig-upload">
    <el-upload
      :show-file-list="false"
      :multiple="multiple"
      :http-request="customUpload"
      :disabled="uploading"
      action="#"
    >
      <el-button :loading="uploading" plain>
        <el-icon style="margin-right:4px"><Upload /></el-icon>{{ uploading ? '上传中…' : '选择文件' }}
      </el-button>
      <template #tip>
        <span class="ig-upload__tip">{{ tip }}</span>
      </template>
    </el-upload>

    <ul v-if="modelValue.length" class="ig-upload__list">
      <li v-for="(u, i) in modelValue" :key="u + i" class="ig-upload__item ig-card">
        <el-icon class="ig-upload__ic"><Document /></el-icon>
        <a :href="u" target="_blank" rel="noopener" class="ig-upload__name ig-ellipsis">
          {{ decodeURIComponent(u.split('/').pop() || u) }}
        </a>
        <el-button text type="danger" size="small" @click="removeAt(i)">
          <el-icon><Close /></el-icon>
        </el-button>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.ig-upload__tip {
  margin-left: var(--ig-sp-3);
  font-size: var(--ig-fs-xs);
  color: var(--ig-ink-400);
}
.ig-upload__list {
  list-style: none;
  margin: var(--ig-sp-3) 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: var(--ig-sp-2);
}
.ig-upload__item {
  display: flex;
  align-items: center;
  gap: var(--ig-sp-2);
  padding: 8px var(--ig-sp-3);
  border-radius: var(--ig-radius);
}
.ig-upload__ic { color: var(--ig-ink-400); flex: none; }
.ig-upload__name {
  flex: 1;
  min-width: 0;
  color: var(--ig-ink-700);
}
.ig-upload__name:hover { color: var(--ig-primary); }
</style>
