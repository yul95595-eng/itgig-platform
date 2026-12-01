import { get, post, put } from './http'
import type {
  ConversationView, MessageView, OpenConversationRequest, SendMessageRequest,
} from '@/types'

export const listConversations = () => get<ConversationView[]>('/conversations')

export const openConversation = (data: OpenConversationRequest) =>
  post<ConversationView>('/conversations', data)

/** 历史消息：before 为消息 id 游标（Long），非时间戳 */
export const listMessages = (conversationId: number, params: { before?: number; size?: number } = {}, silent = false) =>
  get<MessageView[]>(`/conversations/${conversationId}/messages`, params, { silent })

export const sendMessage = (conversationId: number, data: SendMessageRequest) =>
  post<MessageView>(`/conversations/${conversationId}/messages`, data)

/** 标记已读：返回本次标记条数 */
export const markConversationRead = (conversationId: number) =>
  put<number>(`/conversations/${conversationId}/read`, undefined, { silent: true })
