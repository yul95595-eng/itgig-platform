import { get, post, put } from './http'
import type {
  PageResult, ProposalView, PublishRequirementRequest, RequirementSort, RequirementStatus,
  RequirementView,
} from '@/types'

/* type 别名（而非 interface）以满足 get() 的 Record<string, unknown> 隐式索引签名 */
export type RequirementListQuery = {
  status?: RequirementStatus
  category?: string
  q?: string
  skillTag?: string
  budgetMin?: number
  budgetMax?: number
  sort?: RequirementSort
  page?: number
  size?: number
}

export const listRequirements = (params: RequirementListQuery = {}) =>
  get<PageResult<RequirementView>>('/requirements', params)

export const getRequirement = (id: number) => get<RequirementView>(`/requirements/${id}`)

export const publishRequirement = (data: PublishRequirementRequest) =>
  post<RequirementView>('/requirements', data)

export const updateRequirement = (id: number, data: PublishRequirementRequest) =>
  put<RequirementView>(`/requirements/${id}`, data)

export const cancelRequirement = (id: number, reason?: string) =>
  post<RequirementView>(`/requirements/${id}/cancel`, reason ? { reason } : {})

export const myRequirements = (params: { status?: RequirementStatus; page?: number; size?: number } = {}) =>
  get<PageResult<RequirementView>>('/requirements/mine', params)

/** 后端返回 List（非分页） */
export const requirementProposals = (id: number) =>
  get<ProposalView[]>(`/requirements/${id}/proposals`)
