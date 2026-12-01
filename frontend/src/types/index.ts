/* ============================================================
   ITGig 前端类型定义 —— 与后端 DTO 逐字段对齐（小驼峰）
   ============================================================ */

/* ---------------- 枚举（值与后端 domain/enums 一致） ---------------- */

export type Role = 'CLIENT' | 'DEVELOPER' | 'ADMIN'
export type AccountStatus = 'ACTIVE' | 'FROZEN' | 'BANNED'
export type RealnameStatus = 'UNVERIFIED' | 'PENDING' | 'VERIFIED' | 'REJECTED'
export type RequirementStatus =
  | 'PENDING_REVIEW' | 'OPEN' | 'ASSIGNED' | 'COMPLETED' | 'CANCELLED' | 'REJECTED'
export type RequirementCategory = 'WEB' | 'APP' | 'UI' | 'API' | 'DATA' | 'AI' | 'OPS' | 'OTHER'
export type ProposalStatus = 'SUBMITTED' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN'
export type ProjectStatus =
  | 'PENDING_FUNDING' | 'IN_PROGRESS' | 'DELIVERED' | 'REVISION' | 'COMPLETED' | 'CANCELLED' | 'DISPUTED'
export type DeliverableStatus = 'PENDING_ACCEPT' | 'ACCEPTED' | 'REJECTED_REVISION'
export type ReviewDirection = 'CLIENT_TO_DEVELOPER' | 'DEVELOPER_TO_CLIENT'
export type TransactionType =
  | 'RECHARGE' | 'WITHDRAW' | 'WITHDRAW_HOLD' | 'WITHDRAW_REJECT_RETURN'
  | 'ESCROW_FREEZE' | 'ESCROW_RELEASE' | 'PLATFORM_FEE' | 'SETTLE_INCOME' | 'REFUND' | 'ADJUST'
export type TransactionStatus = 'PENDING' | 'SUCCESS' | 'FAILED'
export type TxnDirection = 'IN' | 'OUT'
export type WithdrawStatus = 'PENDING' | 'APPROVED' | 'REJECTED'
export type WithdrawMethod = 'ALIPAY' | 'WECHAT' | 'BANK'
/** 充值订单状态（SPEC §11.3 AMENDMENT v2.1） */
export type RechargeOrderStatus = 'PENDING' | 'PAID' | 'REJECTED' | 'CLOSED'
export type DisputeStatus = 'OPEN' | 'RESOLVED' | 'WITHDRAWN'
export type DisputeResolution = 'REFUND_FULL' | 'REFUND_PARTIAL' | 'RELEASE_FULL' | 'RELEASE_PARTIAL'
export type NotificationType =
  | 'SYSTEM' | 'REQUIREMENT' | 'PROPOSAL' | 'PROJECT' | 'PAYMENT' | 'MESSAGE' | 'REVIEW' | 'ADMIN'
export type ConversationType = 'REQUIREMENT' | 'PROJECT'

/* ---------------- 通用封装 ---------------- */

export interface ApiResponse<T = unknown> {
  code: number
  message: string
  data: T
  timestamp: number
}

export interface PageResult<T> {
  content: T[]
  /** 0 基页码 */
  page: number
  size: number
  totalElements: number
  totalPages: number
}

/* ---------------- 用户 ---------------- */

export interface UserBrief {
  id: number
  nickname: string
  avatarUrl: string | null
  clientRatingAvg: number | null
  clientRatingCount: number
  devRatingAvg: number | null
  devRatingCount: number
  completedProjects: number
  level: number
  levelName: string
  skills: string[]
  bio: string | null
}

export interface UserView {
  id: number
  username: string
  nickname: string
  email: string
  avatarUrl: string | null
  phone: string | null
  bio: string | null
  city: string | null
  skills: string[]
  yearsOfExperience: number | null
  roles: Role[]
  accountStatus: AccountStatus
  realnameStatus: RealnameStatus
  clientRatingAvg: number | null
  clientRatingCount: number
  devRatingAvg: number | null
  devRatingCount: number
  completedProjects: number
  totalEarned: number
  growthValue: number
  level: number
  levelName: string
  profileCompleteness: number
  /** 仅本人或管理员可见，其他人为 null */
  balance: number | null
  frozenAmount: number | null
  createdAt: string
}

export interface GrowthView {
  growthValue: number
  level: number
  levelName: string
  /** Lv6 时为 null（已满级） */
  nextLevelThreshold: number | null
  progressPercent: number
  completedCount: number
  fiveStarCount: number
  feeDiscount: number
  benefits: string[]
}

export interface UpdateProfileRequest {
  nickname?: string
  phone?: string
  city?: string
  bio?: string
  skills?: string[]
  yearsOfExperience?: number
  avatarUrl?: string
}

export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
}

export interface RealnameRequest {
  realName: string
  idCardNo: string
}

/* ---------------- 认证 ---------------- */

export interface RegisterRequest {
  username: string
  email: string
  password: string
  nickname?: string
  roles: Role[]
  phone?: string
  skills?: string[]
  city?: string
}

export interface LoginRequest {
  username: string
  password: string
}

export interface AuthResult {
  accessToken: string
  tokenType: string
  expiresIn: number
  user: UserView
}

/* ---------------- 需求 ---------------- */

export interface RequirementView {
  id: number
  title: string
  description: string
  category: RequirementCategory
  categoryLabel: string
  skillTags: string[]
  budgetMin: number
  budgetMax: number
  expectedDays: number | null
  deadline: string | null
  status: RequirementStatus
  statusLabel: string
  viewCount: number
  bidCount: number
  acceptedProposalId: number | null
  createdAt: string
  publishedAt: string | null
  client: UserBrief
  canBid: boolean
  canManage: boolean
  disputeReason?: string | null
}

export interface PublishRequirementRequest {
  title: string
  description: string
  category: RequirementCategory
  skillTags: string[]
  budgetMin: number
  budgetMax: number
  expectedDays?: number | null
  deadline?: string | null
}

export type RequirementSort = 'latest' | 'budgetDesc' | 'budgetAsc' | 'mostBid'

/* ---------------- 投标 ---------------- */

export interface ProposalView {
  id: number
  requirementId: number
  requirementTitle: string
  price: number
  deliveryDays: number
  coverLetter: string
  portfolioUrl: string | null
  status: ProposalStatus
  statusLabel: string
  decidedAt: string | null
  createdAt: string
  developer: UserBrief
}

export interface CreateProposalRequest {
  price: number
  deliveryDays: number
  coverLetter: string
  portfolioUrl?: string
}

/* ---------------- 项目 ---------------- */

export interface ProjectActions {
  canFund: boolean
  canUpdateProgress: boolean
  canDeliver: boolean
  canAccept: boolean
  canRequestRevision: boolean
  canCancel: boolean
  canDispute: boolean
  canReviewClient: boolean
  canReviewDeveloper: boolean
}

export interface DeliverableView {
  id: number
  round: number
  note: string
  fileUrls: string[]
  status: DeliverableStatus
  statusLabel: string
  submittedBy: string
  submittedAt: string
  reviewNote: string | null
  reviewedAt: string | null
}

export interface TimelineItem {
  time: string
  title: string
  description: string
}

export interface ProjectView {
  id: number
  projectNo: string
  requirementId: number
  proposalId: number
  title: string
  client: UserBrief
  developer: UserBrief
  agreedPrice: number
  feeRate: number
  platformFee: number
  escrowAmount: number
  developerIncome: number
  status: ProjectStatus
  statusLabel: string
  progress: number
  deliverableRound: number
  milestoneNote: string | null
  fundedAt: string | null
  startedAt: string | null
  deliveredAt: string | null
  completedAt: string | null
  cancelledAt: string | null
  closeReason: string | null
  createdAt: string
  actions: ProjectActions
  deliverables: DeliverableView[]
  timeline: TimelineItem[]
  reviewClient: ReviewView | null
  reviewDeveloper: ReviewView | null
}

export interface ProgressRequest {
  progress: number
  note?: string
}

export interface DeliverableRequest {
  note: string
  fileUrls: string[]
}

export interface RevisionRequest {
  note: string
}

export interface CancelProjectRequest {
  reason: string
}

export interface CreateDisputeRequest {
  reason: string
  detail?: string
  claimAmount?: number | null
}

/** GET /projects/dashboard 工作台聚合数据（12 字段，SPEC §6.5） */
export interface DashboardView {
  requirementCount: number
  openCount: number
  bidCount: number
  activeProjects: number
  completedProjects: number
  totalEarned: number
  totalSpent: number
  balance: number
  frozenAmount: number
  avgRating: number | null
  unreadMessages: number
  unreadNotifications: number
}

/* ---------------- 评价 ---------------- */

export interface ReviewView {
  id: number
  projectId: number
  projectTitle: string
  direction: ReviewDirection
  directionLabel: string
  score: number
  qualityScore: number | null
  speedScore: number | null
  serviceScore: number | null
  tags: string[]
  comment: string | null
  fromUser: UserBrief
  toUser: UserBrief
  createdAt: string
}

export interface ReviewRequest {
  score: number
  qualityScore?: number
  speedScore?: number
  serviceScore?: number
  tags?: string[]
  comment?: string
}

/* ---------------- 钱包（SPEC §11：金额字段一律为「资源点」） ---------------- */

export interface WalletView {
  balance: number
  frozenAmount: number
  totalIncome: number
  totalExpense: number
  withdrawableAmount: number
  levelName: string
  withdrawFeeRate: number
  feeDiscountLabel: string
  /** 下单/展示时的兑换汇率：1 元 = exchangeRate 资源点 */
  exchangeRate: number
  /** balance 的人民币换算值 */
  balanceCny: number
  /** frozenAmount 的人民币换算值 */
  frozenCny: number
  /** 固定 "POINT" */
  unit: string
  /** 固定 "资源点" */
  unitLabel: string
}

export interface TransactionView {
  id: number
  txnNo: string
  type: TransactionType
  typeLabel: string
  direction: TxnDirection
  amount: number
  /** 按当前汇率的人民币换算展示值 */
  amountCny: number
  balanceAfter: number
  frozenAfter: number
  status: TransactionStatus
  remark: string | null
  projectId: number | null
  createdAt: string
}

export interface WithdrawView {
  id: number
  points: number
  feePoints: number
  actualPoints: number
  exchangeRate: number
  amountCny: number
  actualCny: number
  method: WithdrawMethod
  methodLabel: string
  accountInfo: string
  realName: string
  status: WithdrawStatus
  statusLabel: string
  txnNo: string | null
  adminRemark: string | null
  createdAt: string
  processedAt: string | null
}

/** GET /wallet/exchange-rate 换算与充值配置（前端缓存） */
export interface ExchangeRateConfig {
  rate: number
  unitLabel: string
  cnySymbol: string
  rechargeMin: number
  redeemMin: number
  rechargeOptions: number[]
  wechatQrUrl: string | null
  sandboxAutoConfirm: boolean
}

export interface RechargeOrderView {
  id: number
  orderNo: string
  points: number
  /** 下单时汇率快照 */
  exchangeRate: number
  amountCny: number
  status: RechargeOrderStatus
  statusLabel: string
  payChannel: string
  qrUrl: string | null
  note: string | null
  /** USER_SANDBOX / ADMIN，未到账为 null */
  confirmedBy: string | null
  paidAt: string | null
  createdAt: string
}

export interface RechargeOrderRequest {
  points: number
}

export interface WithdrawRequest {
  points: number
  method: WithdrawMethod
  accountInfo: string
  realName: string
}

/* ---------------- 纠纷 ---------------- */

export interface DisputeView {
  id: number
  projectId: number
  projectNo: string
  initiatorId: number
  initiatorName: string
  respondentId: number
  respondentName: string
  reason: string
  detail: string | null
  claimAmount: number | null
  status: DisputeStatus
  statusLabel: string
  resolution: DisputeResolution | null
  refundAmount: number | null
  releaseAmount: number | null
  feeAmount: number | null
  adminNote: string | null
  createdAt: string
  resolvedAt: string | null
}

export interface ResolveDisputeRequest {
  resolution: DisputeResolution
  refundAmount?: number | null
  releaseAmount?: number | null
  note?: string
}

/* ---------------- 消息 / 通知 ---------------- */

export interface ConversationView {
  id: number
  conversationType: ConversationType
  conversationTypeLabel: string
  refId: number
  refTitle: string
  peer: UserBrief
  lastMessage: string | null
  lastMessageAt: string | null
  unreadCount: number
}

export interface MessageView {
  id: number
  senderId: number
  senderName: string
  senderAvatar: string | null
  content: string
  fileUrls: string[]
  isRead: boolean
  createdAt: string
  mine: boolean
}

export interface OpenConversationRequest {
  conversationType: ConversationType
  refId: number
  peerId?: number | null
}

export interface SendMessageRequest {
  content: string
  fileUrls?: string[]
}

export interface NotificationView {
  id: number
  type: NotificationType
  typeLabel: string
  title: string
  content: string
  link: string | null
  readFlag: boolean
  createdAt: string
}

/** SSE 事件载荷（data 为 JSON 字符串，需 JSON.parse） */
export interface SseNotificationPayload {
  id: number
  type: NotificationType
  title: string
  content: string
  link: string | null
}

/* ---------------- 文件 ---------------- */

export interface FileView {
  url: string
  name: string
  size: number
}

/* ---------------- 管理后台 ---------------- */

export interface AdminStatsView {
  totalUsers: number
  totalClients: number
  totalDevelopers: number
  totalAdmins: number
  totalRequirements: number
  openRequirements: number
  totalProposals: number
  totalProjects: number
  activeProjects: number
  completedProjects: number
  gmv: number
  platformRevenue: number
  pendingWithdrawAmount: number
  pendingModeration: number
  pendingRealname: number
  pendingDisputes: number
  /** 全体用户 balance + frozen 之和（资源点） */
  totalPointsInCirculation: number
  /** PENDING 充值订单点数合计 */
  pendingRechargeAmount: number
  /** PAID 充值订单点数累计 */
  rechargedPoints: number
  categoryDistribution: { name: string; value: number }[]
  trend: { date: string; count: number; amount: number }[]
}

/** GET /admin/recharge-orders 元素：RechargeOrderView + 下单用户摘要 */
export interface AdminRechargeOrderView extends RechargeOrderView {
  user: { id: number; nickname: string }
}

export interface AdminSettingsView {
  platformFeeRate: number
  autoReview: boolean
  withdrawMinAmount: number
  withdrawFeeRate: number
  escrowAutoAcceptDays: number
  /** 1 元 = N 资源点 */
  exchangeRate: number
  /** 单笔充值下限（资源点） */
  rechargeMin: number
  /** 逗号分隔的快捷充值档位（资源点） */
  rechargeOptions: string
  wechatQrUrl: string
  sandboxAutoConfirm: boolean
}

export interface UpdateSettingsRequest {
  platformFeeRate: number
  autoReview: boolean
  withdrawMinAmount: number
  withdrawFeeRate: number
  /** §5.2 交付后自动验收放款天数，0 表示关闭（AMENDMENT v2.2 起可写） */
  escrowAutoAcceptDays: number
  exchangeRate: number
  rechargeMin: number
  rechargeOptions: string
  wechatQrUrl: string
  sandboxAutoConfirm: boolean
}

export interface StatusUpdateRequest {
  status: AccountStatus
}

export interface WithdrawRejectRequest {
  remark: string
}

/* ---------------- 查询参数辅助 ---------------- */

export interface PageQuery {
  page?: number
  size?: number
}
