import { get, post } from './http'
import type {
  ExchangeRateConfig, PageResult, RechargeOrderRequest, RechargeOrderStatus,
  RechargeOrderView, TransactionType, TransactionView, WalletView,
  WithdrawRequest, WithdrawView,
} from '@/types'

export const getWallet = () => get<WalletView>('/wallet')

export const listTransactions = (params: { type?: TransactionType; page?: number; size?: number } = {}) =>
  get<PageResult<TransactionView>>('/wallet/transactions', params)

/** 换算与充值配置（SPEC §11.5，登录后拉取并缓存） */
export const getExchangeRate = (silent = false) =>
  get<ExchangeRateConfig>('/wallet/exchange-rate', undefined, { silent })

/** 创建充值订单（只下单不动账本，返回 PENDING 订单） */
export const createRechargeOrder = (data: RechargeOrderRequest) =>
  post<RechargeOrderView>('/wallet/recharge-orders', data)

/** 我的充值订单：page 从 0 开始 */
export const listRechargeOrders = (params: { status?: RechargeOrderStatus; page?: number; size?: number } = {}) =>
  get<PageResult<RechargeOrderView>>('/wallet/recharge-orders', params)

/** 沙箱自助确认到账（sandboxAutoConfirm=false 时返回 5008） */
export const confirmRechargeOrder = (id: number) =>
  post<RechargeOrderView>(`/wallet/recharge-orders/${id}/confirm`)

/** 用户主动关闭待支付订单 */
export const cancelRechargeOrder = (id: number) =>
  post<RechargeOrderView>(`/wallet/recharge-orders/${id}/cancel`)

/** 资源点换回（提现） */
export const withdraw = (data: WithdrawRequest) => post<WithdrawView>('/wallet/withdraw', data)

/** 我的提现申请：后端仅支持 page/size，无 status 过滤参数 */
export const listWithdrawals = (params: { page?: number; size?: number } = {}) =>
  get<PageResult<WithdrawView>>('/wallet/withdrawals', params)
