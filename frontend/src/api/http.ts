import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { API_BASE, IDENTITY_KEY, TOKEN_KEY } from '@/config'
import type { ApiResponse } from '@/types'

/* ------------------------------------------------------------------
 * 统一 axios 基础设施
 * - 请求：注入 Authorization: Bearer <token>
 * - 响应：解包 { code, message, data }（code === 0 为成功，返回 data）
 * - 业务错误（code !== 0 但 HTTP 200）：ElMessage.error + reject
 * - HTTP 401：清登录态并跳转 /login
 * - HTTP 403 / 409：中文提示（优先后端 message）
 * - 静默请求：config.silent = true 时不弹错误提示（用于轮询兜底等）
 * ------------------------------------------------------------------ */

export interface HttpConfig extends AxiosRequestConfig {
  silent?: boolean
}

/** 业务错误：携带后端 ErrorCode 数字码，供页面精确处理（如 4003 密码错误、5005 重复评价） */
export class BizError extends Error {
  code: number
  constructor(code: number, message: string) {
    super(message)
    this.name = 'BizError'
    this.code = code
  }
}

const http = axios.create({
  baseURL: API_BASE,
  timeout: 20000,
})

http.interceptors.request.use((cfg) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    cfg.headers = cfg.headers || {}
    cfg.headers.Authorization = `Bearer ${token}`
  }
  return cfg
})

let redirectingToLogin = false

function clearAuthAndRedirect() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(IDENTITY_KEY)
  if (redirectingToLogin) return
  redirectingToLogin = true
  const go = async () => {
    const cur = router.currentRoute.value
    if (cur.path !== '/login') {
      await router.replace({ path: '/login', query: { redirect: cur.fullPath } })
    }
    redirectingToLogin = false
  }
  void go()
}

function isSilent(config: unknown): boolean {
  return (config as HttpConfig | undefined)?.silent === true
}

function fallbackMessage(status: number): string {
  switch (status) {
    case 400: return '请求参数有误'
    case 401: return '登录状态已失效，请重新登录'
    case 403: return '权限不足，无法执行该操作'
    case 404: return '请求的资源不存在'
    case 409: return '当前状态已变化，请刷新后重试'
    case 500: return '服务暂时开小差，请稍后再试'
    default: return '网络异常，请稍后再试'
  }
}

http.interceptors.response.use(
  (res) => {
    const body = res.data as ApiResponse | undefined
    // 非封装响应（如上传返回原始 JSON）直接透传
    if (!body || typeof body !== 'object' || !('code' in body)) {
      return res.data
    }
    if (body.code === 0) {
      return body.data as never
    }
    if (!isSilent(res.config)) {
      ElMessage.error(body.message || fallbackMessage(res.status))
    }
    return Promise.reject(new BizError(body.code, body.message || '操作失败'))
  },
  (error) => {
    if (axios.isCancel(error)) {
      return Promise.reject(error)
    }
    const status: number | undefined = error.response?.status
    const body = error.response?.data as ApiResponse | undefined
    const silent = isSilent(error.config)

    if (status === 401) {
      if (!silent) ElMessage.warning(body?.message || fallbackMessage(401))
      clearAuthAndRedirect()
      return Promise.reject(new BizError(body?.code ?? 2001, body?.message || '未登录'))
    }

    let msg = body?.message || ''
    if (!msg) {
      msg = status ? fallbackMessage(status) : '网络连接失败，请检查后端服务是否可用'
    }
    if (status === 403 && body?.code === 2003) {
      msg = body.message || '请先完成实名认证'
    }
    if (!silent) ElMessage.error(msg)
    return Promise.reject(new BizError(body?.code ?? status ?? -1, msg))
  },
)

export function get<T>(url: string, params?: Record<string, unknown>, cfg?: HttpConfig): Promise<T> {
  return http.get(url, { params, ...cfg }) as unknown as Promise<T>
}

export function post<T>(url: string, data?: unknown, cfg?: HttpConfig): Promise<T> {
  return http.post(url, data, cfg) as unknown as Promise<T>
}

export function put<T>(url: string, data?: unknown, cfg?: HttpConfig): Promise<T> {
  return http.put(url, data, cfg) as unknown as Promise<T>
}

export function del<T>(url: string, cfg?: HttpConfig): Promise<T> {
  return http.delete(url, cfg) as unknown as Promise<T>
}

/** multipart 上传：后端字段名锁死为 file */
export function upload<T>(url: string, file: File, onProgress?: (percent: number) => void): Promise<T> {
  const form = new FormData()
  form.append('file', file)
  return http.post(url, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    onUploadProgress: (e) => {
      if (onProgress && e.total) onProgress(Math.round((e.loaded * 100) / e.total))
    },
  }) as unknown as Promise<T>
}

export default http
