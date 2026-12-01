import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { getExchangeRate } from '@/api/wallet'
import type { ExchangeRateConfig } from '@/types'

/* ------------------------------------------------------------------
 * 资源点换算配置（SPEC §11.5 / §11.6）
 * - 登录后拉取 GET /wallet/exchange-rate 并缓存；
 * - 游客态使用兜底 rate=10（SPEC §11.2 默认汇率），不缓存任何业务数据；
 * - 充值档位、收款码等仅随接口响应存在，不做本地写死。
 * ------------------------------------------------------------------ */

const GUEST_CONFIG: ExchangeRateConfig = {
  rate: 10,
  unitLabel: '资源点',
  cnySymbol: '¥',
  rechargeMin: 0,
  redeemMin: 0,
  rechargeOptions: [],
  wechatQrUrl: null,
  sandboxAutoConfirm: false,
}

export const usePointStore = defineStore('point', () => {
  const config = ref<ExchangeRateConfig>({ ...GUEST_CONFIG })
  const loaded = ref(false)
  let inflight: Promise<void> | null = null

  const rate = computed(() => (config.value.rate > 0 ? config.value.rate : GUEST_CONFIG.rate))
  const unitLabel = computed(() => config.value.unitLabel || GUEST_CONFIG.unitLabel)
  const cnySymbol = computed(() => config.value.cnySymbol || GUEST_CONFIG.cnySymbol)

  /** 点 → 元：toCny(points) = round(points / rate, 2)（与后端 HALF_UP 展示口径一致） */
  function toCny(points: number | string | null | undefined): number {
    const num = typeof points === 'string' ? Number(points) : points
    if (num === null || num === undefined || Number.isNaN(num)) return 0
    return Math.round((num / rate.value) * 100) / 100
  }

  /** 换算文案：≈ ¥120.00 */
  function cnyText(points: number | string | null | undefined): string {
    return `${cnySymbol.value}${toCny(points).toFixed(2)}`
  }

  /** 拉取并缓存换算配置；失败静默保留旧值（默认游客兜底） */
  async function load(force = false): Promise<void> {
    if (loaded.value && !force) return
    if (inflight) return inflight
    inflight = (async () => {
      try {
        config.value = await getExchangeRate(true)
        loaded.value = true
      } catch {
        /* 未登录 / 网络异常：保持默认换算 */
      } finally {
        inflight = null
      }
    })()
    return inflight
  }

  /** 退出登录后回到游客态 */
  function reset() {
    config.value = { ...GUEST_CONFIG }
    loaded.value = false
  }

  return { config, loaded, rate, unitLabel, cnySymbol, toCny, cnyText, load, reset }
})
