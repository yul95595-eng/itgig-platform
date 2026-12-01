import { get, post, put } from './http'
import type {
  ChangePasswordRequest, PageResult, RealnameRequest, UpdateProfileRequest, UserView,
} from '@/types'

/** 公开用户主页 */
export const getUser = (id: number) => get<UserView>(`/users/${id}`)

/** 开发者市场：返回分页 UserView；sort = rating | orders | growth */
export const listDevelopers = (
  params: { q?: string; category?: string; minRating?: number; sort?: 'rating' | 'orders' | 'growth'; page?: number; size?: number } = {},
) => get<PageResult<UserView>>('/developers', params)

export const updateProfile = (data: UpdateProfileRequest) => put<UserView>('/users/me', data)

export const changePassword = (data: ChangePasswordRequest) => post<null>('/users/me/password', data)

export const submitRealname = (data: RealnameRequest) => post<UserView>('/users/me/realname', data)
