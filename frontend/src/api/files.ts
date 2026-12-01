import { upload } from './http'
import type { FileView } from '@/types'

/** 文件上传：multipart 字段名 file；返回 { url, name, size }，url 形如 /api/uploads/xxx */
export const uploadFile = (file: File, onProgress?: (percent: number) => void) =>
  upload<FileView>('/files', file, onProgress)
