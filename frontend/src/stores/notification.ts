import { ref } from 'vue'
import { defineStore } from 'pinia'
import { ElNotification } from 'element-plus'
import { listConversations } from '@/api/chat'
import { listNotifications, markAllRead as apiMarkAllRead, notificationStreamUrl } from '@/api/notifications'
import type { NotificationView } from '@/types'

/**
 * 通知中心 store：
 * - SSE 订阅 /api/notifications/stream?token=（事件 connected / notification）
 * - SSE 载荷为 JSON 字符串，需 JSON.parse
 * - 连接失败自动降级为轮询（每 25s 拉取未读数）
 */
const POLL_INTERVAL = 25_000

export const useNotificationStore = defineStore('notification', () => {
  const unreadNotifications = ref(0)
  const unreadMessages = ref(0)
  const connected = ref(false)
  /** SSE 收到 MESSAGE 通知时自增：聊天面板 watch 该值即时刷新 */
  const messageTick = ref(0)

  let es: EventSource | null = null
  let pollTimer: ReturnType<typeof setInterval> | null = null
  let stopped = true

  const totalUnread = () => unreadNotifications.value + unreadMessages.value

  async function refreshNotificationUnread() {
    try {
      const page = await listNotifications({ unreadOnly: true, page: 0, size: 1 }, true)
      unreadNotifications.value = page.totalElements
    } catch {
      /* 静默：401 由拦截器处理 */
    }
  }

  async function refreshMessageUnread() {
    try {
      const list = await listConversations()
      unreadMessages.value = list.reduce((acc, c) => acc + (c.unreadCount || 0), 0)
    } catch {
      /* 静默 */
    }
  }

  async function refreshAll() {
    await Promise.all([refreshNotificationUnread(), refreshMessageUnread()])
  }

  function startPolling() {
    if (pollTimer) return
    pollTimer = setInterval(() => {
      if (document.visibilityState === 'visible') void refreshAll()
    }, POLL_INTERVAL)
  }

  function stopPolling() {
    if (pollTimer) {
      clearInterval(pollTimer)
      pollTimer = null
    }
  }

  function popup(n: NotificationView) {
    ElNotification({
      title: n.title,
      message: n.content,
      type: n.type === 'PAYMENT' ? 'success' : n.type === 'ADMIN' ? 'warning' : 'info',
      duration: 4500,
      position: 'bottom-right',
    })
  }

  function start(token: string) {
    if (!token || typeof EventSource === 'undefined') {
      // 不支持 SSE 时直接进入轮询兜底
      void refreshAll()
      startPolling()
      return
    }
    stop()
    stopped = false
    try {
      es = new EventSource(notificationStreamUrl(token))
    } catch {
      connected.value = false
      void refreshAll()
      startPolling()
      return
    }

    es.onopen = () => {
      connected.value = true
      stopPolling()
    }

    es.addEventListener('connected', () => {
      connected.value = true
      stopPolling()
    })

    es.addEventListener('notification', (e: MessageEvent<string>) => {
      try {
        const n = JSON.parse(e.data) as NotificationView
        unreadNotifications.value += 1
        if (n.type === 'MESSAGE') {
          unreadMessages.value += 1
          messageTick.value += 1
        }
        popup(n)
        // 通知中心页面打开时由页面自行监听该计数刷新列表
      } catch {
        /* 忽略坏帧 */
      }
    })

    es.onerror = () => {
      connected.value = false
      // EventSource 原生会自动重连；若已关闭则降级轮询
      if (!es || es.readyState === 2 /* CLOSED */) {
        void refreshAll()
        startPolling()
      } else {
        // 保险起见同时开启轮询兜底，SSE 恢复后会停止
        startPolling()
      }
    }

    void refreshAll()
  }

  function stop() {
    stopped = true
    if (es) {
      es.close()
      es = null
    }
    connected.value = false
    stopPolling()
  }

  async function markAll() {
    const count = await apiMarkAllRead()
    unreadNotifications.value = Math.max(0, unreadNotifications.value - (count ?? 0))
  }

  function decrease(count = 1) {
    unreadNotifications.value = Math.max(0, unreadNotifications.value - count)
  }

  function resetMessages() {
    unreadMessages.value = 0
  }

  return {
    unreadNotifications, unreadMessages, connected, messageTick,
    totalUnread, start, stop, refreshAll, refreshNotificationUnread, refreshMessageUnread,
    markAll, decrease, resetMessages,
  }
})

export type { NotificationView }
