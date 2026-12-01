import { get, post, put } from './http'
import type {
  CreateProposalRequest, PageResult, ProjectView, ProposalStatus, ProposalView,
} from '@/types'

export const bid = (requirementId: number, data: CreateProposalRequest) =>
  post<ProposalView>(`/requirements/${requirementId}/proposals`, data)

export const updateProposal = (id: number, data: CreateProposalRequest) =>
  put<ProposalView>(`/proposals/${id}`, data)

/** 选标成交：返回 { project: ProjectView } */
export const acceptProposal = (id: number) =>
  post<{ project: ProjectView }>(`/proposals/${id}/accept`)

export const rejectProposal = (id: number, reason?: string) =>
  post<ProposalView>(`/proposals/${id}/reject`, reason ? { reason } : {})

export const withdrawProposal = (id: number) =>
  post<ProposalView>(`/proposals/${id}/withdraw`)

export const myProposals = (params: { status?: ProposalStatus; page?: number; size?: number } = {}) =>
  get<PageResult<ProposalView>>('/proposals/mine', params)

export const getProposal = (id: number) => get<ProposalView>(`/proposals/${id}`)
