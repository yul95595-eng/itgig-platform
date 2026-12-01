import { del, get, put } from './http'
import { API_BASE } from '@/config'
import type { NotificationType, NotificationView, PageResult } from '@/types'

export const listNotifications = (
  params: { type?: NotificationType; unreadOnly?: boolean; page?: number; size?: number } = {},
  silent = false,
) => get<PageResult<NotificationView>>('/notifications', params, { silent })

export const markNotificationRead = (id: number) => put<null>(`/notifications/${id}/read`)

/** 全部已读：返回处理条数 */
export const markAllRead = () => put<number>('/notifications/read-all')

export const deleteNotification = (id: number) => del<null>(`/notifications/${id}`)

/** SSE 订阅地址：token 经 query 传递（SPEC §6.8） */
export const notificationStreamUrl = (token: string) =>
  `${API_BASE}/notifications/stream?token=${encodeURIComponent(token)}`
