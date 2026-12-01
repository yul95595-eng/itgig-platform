package com.itgig.dto;

import com.itgig.domain.enums.RechargeOrderStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * SPEC §6.10 管理后台 DTO。
 * AMENDMENT v2.1（§11.5）：金额类字段单位一律为「资源点」；
 * SettingsView/UpdateSettingsRequest 追加 point.* 五字段；
 * AdminStatsView 追加资源点流通/充值统计三字段；新增管理端充值订单视图。
 */
public final class AdminDtos {

    private AdminDtos() {}

    /**
     * 平台参数更新请求（PUT /api/admin/settings，JSON body；§11.5 追加同名 5 字段）。
     * AMENDMENT v2.2：追加 escrowAutoAcceptDays —— 托管超时自动验收天数原来只能读不能写
     * （§5.2 参数形同虚设），现与其余参数同等可写；0 表示关闭自动验收。
     */
    public record UpdateSettingsRequest(
            @NotNull @DecimalMin("0.00") @DecimalMax("0.50") BigDecimal platformFeeRate,
            @NotNull Boolean autoReview,
            @NotNull @DecimalMin("0.01") BigDecimal withdrawMinAmount,
            @NotNull @DecimalMin("0.00") @DecimalMax("0.20") BigDecimal withdrawFeeRate,
            @NotNull @Min(0) @Max(365) Integer escrowAutoAcceptDays,
            @NotNull @DecimalMin("1") @DecimalMax("1000") BigDecimal exchangeRate,
            @NotNull @DecimalMin("1") BigDecimal rechargeMin,
            @NotNull String rechargeOptions,
            String wechatQrUrl,
            @NotNull Boolean sandboxAutoConfirm) {}

    /** 平台参数视图（§11.5 追加 exchangeRate/rechargeMin/rechargeOptions/wechatQrUrl/sandboxAutoConfirm） */
    public record SettingsView(
            BigDecimal platformFeeRate,
            Boolean autoReview,
            BigDecimal withdrawMinAmount,
            BigDecimal withdrawFeeRate,
            Integer escrowAutoAcceptDays,
            BigDecimal exchangeRate,
            BigDecimal rechargeMin,
            String rechargeOptions,
            String wechatQrUrl,
            boolean sandboxAutoConfirm) {}

    /** 分类分布点 */
    public record CategoryCount(String name, Long value) {}

    /** 趋势点：某天新需求数与成交金额 */
    public record TrendPoint(LocalDate date, Long count, BigDecimal amount) {}

    /**
     * 管理看板统计。字段名严格等于 SPEC §6.10：
     * totalUsers/totalClients/totalDevelopers/totalRequirements/openRequirements/totalProjects/
     * activeProjects/completedProjects/gmv/platformRevenue/pendingWithdrawAmount/pendingModeration/
     * pendingRealname/pendingDisputes/categoryDistribution/trend。
     * totalAdmins、totalProposals 为附加字段（SPEC 未列，不影响契约）。
     * §11.5 追加：totalPointsInCirculation（全体用户 balance+frozen 之和）、
     * pendingRechargeAmount（PENDING 充值单点数合计）、rechargedPoints（PAID 合计），单位均为资源点。
     */
    public record AdminStatsView(
            Long totalUsers,
            Long totalClients,
            Long totalDevelopers,
            Long totalRequirements,
            Long openRequirements,
            Long totalProjects,
            Long activeProjects,
            Long completedProjects,
            BigDecimal gmv,
            BigDecimal platformRevenue,
            BigDecimal pendingWithdrawAmount,
            Long pendingModeration,
            Long pendingRealname,
            Long pendingDisputes,
            Long totalAdmins,
            Long totalProposals,
            List<CategoryCount> categoryDistribution,
            List<TrendPoint> trend,
            BigDecimal totalPointsInCirculation,
            BigDecimal pendingRechargeAmount,
            BigDecimal rechargedPoints) {}

    /** 管理端充值订单里的用户简要（§11.5 user:{id,nickname}） */
    public record RechargeOrderUserView(Long id, String nickname) {}

    /**
     * 管理端充值订单视图（§11.5）：RechargeOrderView 全部字段 + user:{id,nickname}，
     * 金额字段单位=资源点，amountCny 为下单时汇率快照折算的人民币。
     */
    public record AdminRechargeOrderView(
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
            LocalDateTime createdAt,
            RechargeOrderUserView user) {}

    /** 实名审核请求 */
    public record RealnameAuditRequest(boolean approve, String reason) {}

    /** 账号状态调整请求（§6.10 PUT /api/admin/users/{id}/status，JSON body） */
    public record StatusUpdateRequest(@NotNull com.itgig.domain.enums.AccountStatus status) {}

    /** 管理端驳回提现（§6.10 锁死 body 字段名为 remark） */
    public record WithdrawRejectRequest(String remark) {}
}
