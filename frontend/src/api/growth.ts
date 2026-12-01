import { get, post } from './http'
import type { GrowthView } from '@/types'

/** 每日签到 +5 成长值；重复签到 5006/409 */
export const checkin = () => post<GrowthView>('/users/me/checkin')

export const getGrowth = () => get<GrowthView>('/users/me/growth')
