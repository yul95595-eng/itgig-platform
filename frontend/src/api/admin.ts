import { get, post, put } from './http'
import type {
  AccountStatus, AdminRechargeOrderView, AdminSettingsView, AdminStatsView, DisputeResolution, DisputeStatus,
  DisputeView, PageResult, ProjectStatus, ProjectView, RechargeOrderStatus, RequirementStatus, RequirementView,
  TransactionType, TransactionView, UpdateSettingsRequest, UserView,
  WithdrawStatus, WithdrawView, Role,
} from '@/types'

/* ---------- 看板 ---------- */
export const getStats = () => get<AdminStatsView>('/admin/stats')

/* ---------- 需求审核 ---------- */
export const listRequirements = (params: { status?: RequirementStatus; q?: string; page?: number; size?: number } = {}) =>
  get<PageResult<RequirementView>>('/admin/requirements', params)

export const approveRequirement = (id: number) => post<RequirementView>(`/admin/requirements/${id}/approve`)

export const rejectRequirement = (id: number, reason?: string) =>
  post<RequirementView>(`/admin/requirements/${id}/reject`, { approve: false, reason })

/* ---------- 用户管理 ---------- */
export const listUsers = (params: { role?: Role; status?: AccountStatus; q?: string; page?: number; size?: number } = {}) =>
  get<PageResult<UserView>>('/admin/users', params)

export const setUserStatus = (id: number, status: AccountStatus) =>
  put<UserView>(`/admin/users/${id}/status`, { status })

/* ---------- 实名审核 ---------- */
/** 后端返回 List（非分页） */
export const pendingRealnames = () => get<UserView[]>('/admin/realname/pending')

export const approveRealname = (id: number) => post<UserView>(`/admin/users/${id}/realname/approve`)

export const rejectRealname = (id: number, reason?: string) =>
  post<UserView>(`/admin/users/${id}/realname/reject`, { approve: false, reason })

/* ---------- 提现审核 ---------- */
export const listWithdrawals = (params: { status?: WithdrawStatus; page?: number; size?: number } = {}) =>
  get<PageResult<WithdrawView>>('/admin/withdrawals', params)

export const approveWithdrawal = (id: number) => post<WithdrawView>(`/admin/withdrawals/${id}/approve`)

/** 驳回字段名后端锁死为 remark */
export const rejectWithdrawal = (id: number, remark: string) =>
  post<WithdrawView>(`/admin/withdrawals/${id}/reject`, { remark })

/* ---------- 充值订单审核（SPEC §11.5） ---------- */
export const listRechargeOrders = (params: { status?: RechargeOrderStatus; q?: string; page?: number; size?: number } = {}) =>
  get<PageResult<AdminRechargeOrderView>>('/admin/recharge-orders', params)

export const approveRechargeOrder = (id: number) =>
  post<AdminRechargeOrderView>(`/admin/recharge-orders/${id}/approve`)

/** 驳回充值订单：字段名后端锁死为 remark */
export const rejectRechargeOrder = (id: number, remark: string) =>
  post<AdminRechargeOrderView>(`/admin/recharge-orders/${id}/reject`, { remark })

/* ---------- 纠纷仲裁 ---------- */
export const listDisputes = (params: { status?: DisputeStatus; page?: number; size?: number } = {}) =>
  get<PageResult<DisputeView>>('/admin/disputes', params)

export const getDispute = (id: number) => get<DisputeView>(`/admin/disputes/${id}`)

export const resolveDispute = (id: number, data: {
  resolution: DisputeResolution
  refundAmount?: number | null
  releaseAmount?: number | null
  note?: string
}) => post<DisputeView>(`/admin/disputes/${id}/resolve`, data)

/* ---------- 项目与流水查询 ---------- */
export const listProjects = (params: { status?: ProjectStatus; q?: string; page?: number; size?: number } = {}) =>
  get<PageResult<ProjectView>>('/admin/projects', params)

export const listTransactions = (params: { userId?: number; type?: TransactionType; page?: number; size?: number } = {}) =>
  get<PageResult<TransactionView>>('/admin/transactions', params)

/* ---------- 平台参数 ---------- */
export const getSettings = () => get<AdminSettingsView>('/admin/settings')

export const updateSettings = (data: UpdateSettingsRequest) => put<AdminSettingsView>('/admin/settings', data)
