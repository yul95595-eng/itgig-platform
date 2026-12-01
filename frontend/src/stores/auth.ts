import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { fetchMe as apiFetchMe, login as apiLogin, logout as apiLogout, register as apiRegister } from '@/api/auth'
import { IDENTITY_KEY, TOKEN_KEY } from '@/config'
import { usePointStore } from './point'
import type { AuthResult, LoginRequest, RegisterRequest, Role, UserView } from '@/types'

export type Identity = 'CLIENT' | 'DEVELOPER'

function readStoredIdentity(): Identity {
  return localStorage.getItem(IDENTITY_KEY) === 'DEVELOPER' ? 'DEVELOPER' : 'CLIENT'
}

function pickDefaultIdentity(roles: Role[] | undefined): Identity {
  if (roles?.includes('DEVELOPER') && !roles?.includes('CLIENT')) return 'DEVELOPER'
  return 'CLIENT'
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(localStorage.getItem(TOKEN_KEY) || '')
  const user = ref<UserView | null>(null)
  const identity = ref<Identity>(readStoredIdentity())
  const bootstrapped = ref(false)

  const isLoggedIn = computed(() => !!token.value)
  const roles = computed<Role[]>(() => user.value?.roles ?? [])
  const isClient = computed(() => roles.value.includes('CLIENT'))
  const isDeveloper = computed(() => roles.value.includes('DEVELOPER'))
  const isAdmin = computed(() => roles.value.includes('ADMIN'))
  const userId = computed(() => user.value?.id ?? null)

  /** 当前身份仅在用户拥有对应角色时生效 */
  const effectiveIdentity = computed<Identity>(() => {
    if (identity.value === 'DEVELOPER' && isDeveloper.value) return 'DEVELOPER'
    if (identity.value === 'CLIENT' && isClient.value) return 'CLIENT'
    if (isDeveloper.value) return 'DEVELOPER'
    return 'CLIENT'
  })

  function applyAuth(res: AuthResult) {
    token.value = res.accessToken
    user.value = res.user
    localStorage.setItem(TOKEN_KEY, res.accessToken)
    const def = pickDefaultIdentity(res.user.roles)
    // 若存储身份与角色不匹配则纠正
    identity.value = res.user.roles.includes(def) ? def : readStoredIdentity()
    if (!res.user.roles.includes(identity.value)) identity.value = def
    localStorage.setItem(IDENTITY_KEY, identity.value)
    // 登录/注册成功后刷新资源点换算配置（SPEC §11.6）
    void usePointStore().load(true)
  }

  function clear() {
    token.value = ''
    user.value = null
    bootstrapped.value = false
    localStorage.removeItem(TOKEN_KEY)
    usePointStore().reset()
  }

  async function login(payload: LoginRequest) {
    const res = await apiLogin(payload)
    applyAuth(res)
    return res
  }

  async function register(payload: RegisterRequest) {
    const res = await apiRegister(payload)
    applyAuth(res)
    return res
  }

  /** 拉取当前用户；失败（401）已由拦截器清理并跳转 */
  async function fetchMe() {
    const u = await apiFetchMe()
    user.value = u
    if (!u.roles.includes(identity.value)) {
      identity.value = pickDefaultIdentity(u.roles)
      localStorage.setItem(IDENTITY_KEY, identity.value)
    }
    bootstrapped.value = true
    // 带 token 刷新页面时同样确保换算配置已缓存
    void usePointStore().load()
    return u
  }

  /** 局部更新（保存资料后合并响应，避免重新拉全量） */
  function patchUser(u: UserView) {
    user.value = u
  }

  function switchIdentity(next: Identity) {
    if (next === 'DEVELOPER' && !isDeveloper.value) return
    if (next === 'CLIENT' && !isClient.value) return
    identity.value = next
    localStorage.setItem(IDENTITY_KEY, next)
  }

  async function logout() {
    try {
      await apiLogout()
    } catch {
      /* 忽略登出接口异常，本地照常清理 */
    }
    clear()
  }

  return {
    token, user, identity, bootstrapped,
    isLoggedIn, roles, isClient, isDeveloper, isAdmin, userId, effectiveIdentity,
    login, register, fetchMe, patchUser, switchIdentity, logout, clear,
  }
})
