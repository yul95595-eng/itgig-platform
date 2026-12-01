import { get, post, put } from './http'
import type {
  CancelProjectRequest, CreateDisputeRequest, DashboardView, DeliverableRequest, DisputeView,
  PageResult, ProgressRequest, ProjectStatus, ProjectView, RevisionRequest,
} from '@/types'

export const myProjects = (params: { role?: 'client' | 'developer'; status?: ProjectStatus; page?: number; size?: number } = {}) =>
  get<PageResult<ProjectView>>('/projects/mine', params)

export const getProject = (id: number) => get<ProjectView>(`/projects/${id}`)

/** 托管付款：无请求体 */
export const fundEscrow = (id: number) => post<ProjectView>(`/projects/${id}/escrow`)

export const updateProgress = (id: number, data: ProgressRequest) =>
  put<ProjectView>(`/projects/${id}/progress`, data)

export const submitDeliverable = (id: number, data: DeliverableRequest) =>
  post<ProjectView>(`/projects/${id}/deliverables`, data)

/** 验收结算：note 可选 */
export const acceptProject = (id: number, note?: string) =>
  post<ProjectView>(`/projects/${id}/accept`, note ? { note } : {})

export const requestRevision = (id: number, note: string) =>
  post<ProjectView>(`/projects/${id}/request-revision`, { note } satisfies RevisionRequest)

export const cancelProject = (id: number, reason: string) =>
  post<ProjectView>(`/projects/${id}/cancel`, { reason } satisfies CancelProjectRequest)

export const createDispute = (id: number, data: CreateDisputeRequest) =>
  post<DisputeView>(`/projects/${id}/disputes`, data)

export const getDashboard = () => get<DashboardView>('/projects/dashboard')
