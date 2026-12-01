package com.itgig.dto;

import com.itgig.domain.enums.RechargeOrderStatus;
import com.itgig.domain.enums.TransactionType;
import com.itgig.domain.enums.TxnDirection;
import com.itgig.domain.enums.WithdrawMethod;
import com.itgig.domain.enums.WithdrawStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * SPEC §6.7 + §11.5（AMENDMENT v2.1）钱包 / 充值订单 / 提现 DTO。
 * 金额字段语义单位 = 资源点（§11.1）；*Cny 后缀字段为按汇率（或订单快照汇率）换算的人民币展示值。
 * 所有写接口 JSON body（严禁 @RequestParam 承载业务数据）。
 * 旧 POST /wallet/recharge 的 RechargeRequest 已删除——充值必须经 recharge_orders 落单确认（§11 第 4 条）。
 */
public final class WalletDtos {

    private WalletDtos() {}

    /** §11.5 创建充值订单请求：只带点数；下限校验在服务层（5007，读 point.recharge.min） */
    public record CreateRechargeOrderRequest(
            @NotNull @DecimalMin("0.01") BigDecimal points) {}

    /** §11.4.5 提现申请请求：amount 更名为 points（资源点），破坏性变更 */
    public record WithdrawRequest(
            @NotNull @DecimalMin("0.01") BigDecimal points,
            @NotNull WithdrawMethod method,
            @NotBlank @Size(max = 255) String accountInfo,
            @NotBlank @Size(max = 50) String realName) {}

    /**
     * §11.5 WithdrawView（破坏性变更）：
     * points/feePoints/actualPoints 为资源点；amountCny/actualCny 按下单时汇率快照折算。
     */
    public record WithdrawView(
            Long id,
            BigDecimal points,
            BigDecimal feePoints,
            BigDecimal actualPoints,
            BigDecimal exchangeRate,
            BigDecimal amountCny,
            BigDecimal actualCny,
            WithdrawMethod method,
            String methodLabel,
            String accountInfo,
            String realName,
            WithdrawStatus status,
            String statusLabel,
            String txnNo,
            String adminRemark,
            LocalDateTime createdAt,
            LocalDateTime processedAt) {}

    /** 提现审核请求（approve=false 时 reason 必填，服务层校验） */
    public record WithdrawAuditRequest(boolean approve, @Size(max = 255) String reason) {}

    /** §11.5 充值订单驳回请求 */
    public record RechargeRejectRequest(@Size(max = 255) String remark) {}

    /**
     * 钱包视图（§6.7 原字段，单位=资源点）+ §11.5 追加换算字段。
     * unit 恒为 "POINT"，unitLabel 恒为 "资源点"。
     */
    public record WalletView(
            BigDecimal balance,
            BigDecimal frozenAmount,
            BigDecimal totalIncome,
            BigDecimal totalExpense,
            BigDecimal withdrawableAmount,
            String levelName,
            BigDecimal withdrawFeeRate,
            String feeDiscountLabel,
            BigDecimal exchangeRate,
            BigDecimal balanceCny,
            BigDecimal frozenCny,
            String unit,
            String unitLabel) {}

    /** 账本流水视图（§6.7 原字段，amount 单位=资源点）+ §11.5 追加 amountCny（按当前汇率展示用） */
    public record TransactionView(
            Long id,
            String txnNo,
            TransactionType type,
            String typeLabel,
            TxnDirection direction,
            BigDecimal amount,
            BigDecimal balanceAfter,
            BigDecimal frozenAfter,
            String status,
            String remark,
            Long projectId,
            LocalDateTime createdAt,
            BigDecimal amountCny) {}

    /** §11.5 RechargeOrderView（命名逐字锁定） */
    public record RechargeOrderView(
            Long id,
            String orderNo,
            BigDecimal points,
            BigDecimal exchangeRate,
            BigDecimal amountCny,
            RechargeOrderStatus status,
            String statusLabel,
            String payChannel,
            String qrUrl,
            String note,
            String confirmedBy,
            LocalDateTime paidAt,
            LocalDateTime createdAt) {}

    /** §11.5 公共换算接口 GET /api/wallet/exchange-rate 响应 */
    public record ExchangeRateView(
            BigDecimal rate,
            String unitLabel,
            String cnySymbol,
            BigDecimal rechargeMin,
            BigDecimal redeemMin,
            List<BigDecimal> rechargeOptions,
            String wechatQrUrl,
            boolean sandboxAutoConfirm) {}

    /** 管理端仲裁分账请求（§5.2：refund+release+fee 必须守恒等于托管额，单位=资源点） */
    public record ResolveDisputeRequest(
            @NotBlank String resolution,
            BigDecimal refundAmount,
            BigDecimal releaseAmount,
            @Size(max = 500) String note) {}
}
