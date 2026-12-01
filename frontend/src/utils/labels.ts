import type {
  AccountStatus, DeliverableStatus, DisputeResolution, DisputeStatus, NotificationType,
  ProjectStatus, ProposalStatus, RechargeOrderStatus, RealnameStatus, RequirementCategory, RequirementStatus,
  ReviewDirection, Role, TransactionType, WithdrawMethod, WithdrawStatus,
} from '@/types'

/**
 * 枚举中文标签：与后端 domain/enums 的 label 一一对应（SPEC §3）。
 * 列表/详情展示优先用后端返回的 *Label 字段；此处用于筛选下拉与选项构造。
 */

export const CATEGORY_LABELS: Record<RequirementCategory, string> = {
  WEB: '网站开发', APP: '移动应用', UI: 'UI设计', API: '接口与后端',
  DATA: '数据分析', AI: '人工智能', OPS: '运维部署', OTHER: '其他',
}

export const REQUIREMENT_STATUS_LABELS: Record<RequirementStatus, string> = {
  PENDING_REVIEW: '待审核', OPEN: '招募中', ASSIGNED: '已成交',
  COMPLETED: '已完成', CANCELLED: '已取消', REJECTED: '审核未通过',
}

export const PROJECT_STATUS_LABELS: Record<ProjectStatus, string> = {
  PENDING_FUNDING: '待托管付款', IN_PROGRESS: '进行中', DELIVERED: '已交付待验收',
  REVISION: '需修改', COMPLETED: '已完成', CANCELLED: '已取消', DISPUTED: '纠纷中',
}

export const PROPOSAL_STATUS_LABELS: Record<ProposalStatus, string> = {
  SUBMITTED: '已提交', ACCEPTED: '已中选', REJECTED: '未中选', WITHDRAWN: '已撤回',
}

export const DELIVERABLE_STATUS_LABELS: Record<DeliverableStatus, string> = {
  PENDING_ACCEPT: '待验收', ACCEPTED: '已验收', REJECTED_REVISION: '要求修改',
}

export const ACCOUNT_STATUS_LABELS: Record<AccountStatus, string> = {
  ACTIVE: '正常', FROZEN: '已冻结', BANNED: '已封禁',
}

export const REALNAME_STATUS_LABELS: Record<RealnameStatus, string> = {
  UNVERIFIED: '未认证', PENDING: '审核中', VERIFIED: '已认证', REJECTED: '已驳回',
}

export const TXN_TYPE_LABELS: Record<TransactionType, string> = {
  RECHARGE: '充值', WITHDRAW: '提现出金', WITHDRAW_HOLD: '提现冻结',
  WITHDRAW_REJECT_RETURN: '提现退回', ESCROW_FREEZE: '托管冻结', ESCROW_RELEASE: '托管释放',
  PLATFORM_FEE: '平台服务费', SETTLE_INCOME: '结算收入', REFUND: '退款', ADJUST: '系统调整',
}

export const WITHDRAW_STATUS_LABELS: Record<WithdrawStatus, string> = {
  PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回',
}

export const WITHDRAW_METHOD_LABELS: Record<WithdrawMethod, string> = {
  ALIPAY: '支付宝', WECHAT: '微信', BANK: '银行卡',
}

/** 充值订单状态标签（SPEC §11.3） */
export const RECHARGE_ORDER_STATUS_LABELS: Record<RechargeOrderStatus, string> = {
  PENDING: '待支付', PAID: '已到账', REJECTED: '已驳回', CLOSED: '已关闭',
}

/** 沙箱自助确认标记 */
export const RECHARGE_CONFIRMED_BY_LABELS: Record<string, string> = {
  USER_SANDBOX: '沙箱自助确认', ADMIN: '管理员审核',
}

export const DISPUTE_STATUS_LABELS: Record<DisputeStatus, string> = {
  OPEN: '仲裁中', RESOLVED: '已裁决', WITHDRAWN: '已撤回',
}

export const DISPUTE_RESOLUTION_LABELS: Record<DisputeResolution, string> = {
  REFUND_FULL: '全额退款客户', REFUND_PARTIAL: '部分退款客户',
  RELEASE_FULL: '全额放款开发者', RELEASE_PARTIAL: '部分放款开发者',
}

export const NOTIFICATION_TYPE_LABELS: Record<NotificationType, string> = {
  SYSTEM: '系统', REQUIREMENT: '需求', PROPOSAL: '投标', PROJECT: '项目',
  PAYMENT: '资金', MESSAGE: '消息', REVIEW: '评价', ADMIN: '平台管理',
}

export const REVIEW_DIRECTION_LABELS: Record<ReviewDirection, string> = {
  CLIENT_TO_DEVELOPER: '客户评价开发者', DEVELOPER_TO_CLIENT: '开发者评价客户',
}

export const ROLE_LABELS: Record<Role, string> = {
  CLIENT: '需求方', DEVELOPER: '接单方', ADMIN: '管理员',
}

/** Element Plus tag type（'' 表示 primary 绿底浅色） */
export type TagType = 'primary' | 'success' | 'warning' | 'danger' | 'info'

export function requirementStatusTag(s: RequirementStatus): TagType {
  switch (s) {
    case 'OPEN': return 'success'
    case 'PENDING_REVIEW': return 'warning'
    case 'ASSIGNED': return 'primary'
    case 'COMPLETED': return 'info'
    default: return 'info'
  }
}

export function projectStatusTag(s: ProjectStatus): TagType {
  switch (s) {
    case 'PENDING_FUNDING': return 'warning'
    case 'IN_PROGRESS': return 'primary'
    case 'DELIVERED': return 'success'
    case 'REVISION': return 'warning'
    case 'COMPLETED': return 'info'
    case 'DISPUTED': return 'danger'
    default: return 'info'
  }
}

export function proposalStatusTag(s: ProposalStatus): TagType {
  switch (s) {
    case 'SUBMITTED': return 'warning'
    case 'ACCEPTED': return 'success'
    case 'REJECTED': return 'info'
    default: return 'info'
  }
}

export function accountStatusTag(s: AccountStatus): TagType {
  return s === 'ACTIVE' ? 'success' : s === 'FROZEN' ? 'warning' : 'danger'
}

export function realnameStatusTag(s: RealnameStatus): TagType {
  return s === 'VERIFIED' ? 'success' : s === 'PENDING' ? 'warning' : s === 'REJECTED' ? 'danger' : 'info'
}

export function withdrawStatusTag(s: WithdrawStatus): TagType {
  return s === 'PENDING' ? 'warning' : s === 'APPROVED' ? 'success' : 'danger'
}

export function rechargeOrderStatusTag(s: RechargeOrderStatus): TagType {
  return s === 'PENDING' ? 'warning' : s === 'PAID' ? 'success' : s === 'REJECTED' ? 'danger' : 'info'
}

export function disputeStatusTag(s: DisputeStatus): TagType {
  return s === 'OPEN' ? 'danger' : s === 'RESOLVED' ? 'success' : 'info'
}

export function deliverableStatusTag(s: DeliverableStatus): TagType {
  return s === 'PENDING_ACCEPT' ? 'warning' : s === 'ACCEPTED' ? 'success' : 'danger'
}

/* ---------- 下拉选项构造 ---------- */

export function optionsOf<K extends string>(map: Record<K, string>) {
  return (Object.keys(map) as K[]).map((value) => ({ value, label: map[value] }))
}

export const CATEGORY_OPTIONS = optionsOf(CATEGORY_LABELS)
export const WITHDRAW_METHOD_OPTIONS = optionsOf(WITHDRAW_METHOD_LABELS)
export const DISPUTE_RESOLUTION_OPTIONS = optionsOf(DISPUTE_RESOLUTION_LABELS)

/** 等级名（与后端 GrowthService 阈值同源） */
export const LEVEL_THRESHOLDS = [0, 500, 1000, 2000, 5000, 10000]
export const LEVEL_NAMES = ['新手开发者', '初级开发者', '中级开发者', '高级开发者', '资深开发者', '专家开发者']
