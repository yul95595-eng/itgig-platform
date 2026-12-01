import { get, post } from './http'
import type { PageResult, ReviewDirection, ReviewRequest, ReviewView } from '@/types'

/** 提交评价：项目 COMPLETED 且本方向未评，否则 5005/409 */
export const submitReview = (projectId: number, data: ReviewRequest) =>
  post<ReviewView>(`/projects/${projectId}/reviews`, data)

export const listUserReviews = (
  userId: number,
  params: { direction?: ReviewDirection; page?: number; size?: number } = {},
) => get<PageResult<ReviewView>>(`/users/${userId}/reviews`, params)
