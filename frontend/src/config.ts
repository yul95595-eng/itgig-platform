/** 统一 API 前缀：开发环境经 Vite 代理转发到后端，禁止硬编码主机地址 */
export const API_BASE = '/api'

/** 登录态 token 在 localStorage 中的键名（SPEC §7.1） */
export const TOKEN_KEY = 'itgig_token'

/** 当前身份在 localStorage 中的键名（CLIENT / DEVELOPER 双身份切换） */
export const IDENTITY_KEY = 'itgig_identity'
