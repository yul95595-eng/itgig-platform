import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import isSameOrBefore from 'dayjs/plugin/isSameOrBefore'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.extend(isSameOrBefore)
dayjs.locale('zh-cn')

/**
 * 后端 JacksonConfig 把 BigDecimal 全局序列化为字符串（防精度丢失），
 * 所以前端拿到的评分/金额是 "4.8" 而不是 4.8。
 * 凡是要做 toFixed、比较、加减的数值字段，先过这里归一化成 number。
 */
export function num(value: number | string | null | undefined, fallback = 0): number {
  if (value === null || value === undefined || value === '') return fallback
  const n = typeof value === 'number' ? value : Number(value)
  return Number.isNaN(n) ? fallback : n
}

/**
 * 金额格式化：1234.5 → ¥1,234.50
 * 后端时间格式为 `yyyy-MM-dd HH:mm:ss`（无时区后缀），dayjs 可直接解析。
 */
export function formatMoney(value: number | string | null | undefined, withSymbol = true): string {
  if (value === null || value === undefined || value === '') return withSymbol ? '¥0.00' : '0.00'
  const num = typeof value === 'string' ? Number(value) : value
  if (Number.isNaN(num)) return withSymbol ? '¥0.00' : '0.00'
  const s = num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
  return withSymbol ? `¥${s}` : s
}

/** 带正负号的金额：+¥100.00 / -¥100.00 */
export function formatSignedMoney(value: number, direction?: 'IN' | 'OUT'): string {
  const sign = direction === 'IN' ? '+' : direction === 'OUT' ? '-' : value >= 0 ? '+' : ''
  const abs = Math.abs(value)
  return `${sign}${formatMoney(abs)}`
}

/** 预算区间：¥1,000 – ¥5,000 */
export function formatBudget(min: number, max: number): string {
  return `${formatMoney(min)} – ${formatMoney(max)}`
}

/* ---------------- 资源点（SPEC §11：站内计价主单位） ---------------- */

/** 点数纯数字：1200 → 1,200；带小数保留两位 */
export function pointsNumber(value: number | string | null | undefined): string {
  if (value === null || value === undefined || value === '') return '0'
  const num = typeof value === 'string' ? Number(value) : value
  if (Number.isNaN(num)) return '0'
  return Number.isInteger(num)
    ? num.toLocaleString('zh-CN', { maximumFractionDigits: 0 })
    : num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

/** 点数展示：1200 → 1,200 点 */
export function formatPoints(value: number | string | null | undefined): string {
  return `${pointsNumber(value)} 点`
}

/** 带正负号的点数：+1,200 点 / -300 点 */
export function formatSignedPoints(value: number, direction?: 'IN' | 'OUT'): string {
  const sign = direction === 'IN' ? '+' : direction === 'OUT' ? '-' : value >= 0 ? '+' : '-'
  return `${sign}${formatPoints(Math.abs(value))}`
}

/** 点数预算区间：3,000 – 8,000 点 */
export function formatPointBudget(min: number, max: number): string {
  return `${pointsNumber(min)} – ${pointsNumber(max)} 点`
}

/** 百分比：0.08 → 8%（保留最多 2 位小数并去掉尾零） */
export function formatPercent(ratio: number | null | undefined, digits = 2): string {
  if (ratio === null || ratio === undefined || Number.isNaN(ratio)) return '-'
  const v = Number((ratio * 100).toFixed(digits))
  return `${v}%`
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '-'
  const d = dayjs(value)
  return d.isValid() ? d.format('YYYY-MM-DD HH:mm') : value
}

export function formatDate(value: string | null | undefined): string {
  if (!value) return '-'
  const d = dayjs(value)
  return d.isValid() ? d.format('YYYY-MM-DD') : value
}

/** 相对时间：3 分钟前；超过 30 天显示绝对日期 */
export function fromNow(value: string | null | undefined): string {
  if (!value) return '-'
  const d = dayjs(value)
  if (!d.isValid()) return value
  if (dayjs().subtract(30, 'day').isAfter(d)) return d.format('YYYY-MM-DD HH:mm')
  return d.fromNow()
}

/** 相对时间（始终带绝对时间 tooltip 用） */
export function absoluteOf(value: string | null | undefined): string {
  return formatDateTime(value)
}

export function avatarText(nickname: string | null | undefined): string {
  if (!nickname) return '?'
  const t = nickname.trim()
  return t ? t.slice(0, 1).toUpperCase() : '?'
}
