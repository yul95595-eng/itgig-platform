package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.common.PageResult;
import com.itgig.domain.enums.RechargeOrderStatus;
import com.itgig.domain.enums.TransactionType;
import com.itgig.dto.WalletDtos.CreateRechargeOrderRequest;
import com.itgig.dto.WalletDtos.ExchangeRateView;
import com.itgig.dto.WalletDtos.RechargeOrderView;
import com.itgig.dto.WalletDtos.TransactionView;
import com.itgig.dto.WalletDtos.WalletView;
import com.itgig.dto.WalletDtos.WithdrawRequest;
import com.itgig.dto.WalletDtos.WithdrawView;
import com.itgig.security.CurrentUser;
import com.itgig.service.RechargeOrderService;
import com.itgig.service.WalletService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * SPEC §6.7 + §11.5 钱包端点（单位=资源点）。
 * 全部操作只作用于【当前登录者本人】钱包（userId 取自 SecurityPrincipal）。
 * 旧 POST /api/wallet/recharge 已删除（§11 第 4 条）：充值必须经 recharge_orders 下单 +
 * 沙箱确认 / 管理员审核产生账本，接口层不存在任何"凭空加钱"通道。
 */
@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final WalletService walletService;
    private final RechargeOrderService rechargeOrderService;

    public WalletController(WalletService walletService, RechargeOrderService rechargeOrderService) {
        this.walletService = walletService;
        this.rechargeOrderService = rechargeOrderService;
    }

    /** 钱包概览（§11.5：资源点余额 + 人民币换算展示） */
    @GetMapping
    public ApiResponse<WalletView> wallet() {
        return ApiResponse.ok(walletService.view(CurrentUser.userId()));
    }

    /** §11.5 公共换算接口（登录可用，前端启动后缓存） */
    @GetMapping("/exchange-rate")
    public ApiResponse<ExchangeRateView> exchangeRate() {
        return ApiResponse.ok(walletService.exchangeRateInfo());
    }

    /** 流水分页（不可变账本），type 可选 */
    @GetMapping("/transactions")
    public ApiResponse<PageResult<TransactionView>> transactions(
            @RequestParam(required = false) TransactionType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(walletService.transactions(CurrentUser.userId(), type, page, size));
    }

    /** §11.4.1 创建充值订单：只落单，不动钱包不写账本 */
    @PostMapping("/recharge-orders")
    public ApiResponse<RechargeOrderView> createRechargeOrder(
            @Valid @RequestBody CreateRechargeOrderRequest req) {
        return ApiResponse.ok(RechargeOrderService.toView(
                rechargeOrderService.create(CurrentUser.userId(), req.points())));
    }

    /** §11.5 本人充值订单分页（status 可选） */
    @GetMapping("/recharge-orders")
    public ApiResponse<PageResult<RechargeOrderView>> rechargeOrders(
            @RequestParam(required = false) RechargeOrderStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(rechargeOrderService.listForUser(CurrentUser.userId(), status, page, size));
    }

    /** §11.4.2 沙箱自助确认到账（沙箱关闭时 409/5008；幂等二次确认 409） */
    @PostMapping("/recharge-orders/{id}/confirm")
    public ApiResponse<RechargeOrderView> confirmRechargeOrder(@PathVariable Long id) {
        return ApiResponse.ok(RechargeOrderService.toView(
                rechargeOrderService.confirmBySandbox(CurrentUser.userId(), id)));
    }

    /** §11.4.4 用户关闭待支付订单（仅 PENDING 且本人） */
    @PostMapping("/recharge-orders/{id}/cancel")
    public ApiResponse<RechargeOrderView> cancelRechargeOrder(@PathVariable Long id) {
        return ApiResponse.ok(RechargeOrderService.toView(
                rechargeOrderService.cancel(CurrentUser.userId(), id)));
    }

    /** §11.4.5 提现申请（点数）：校验最低额（5004）→ 冻结余额 → 生成提现单（含汇率快照） */
    @PostMapping("/withdraw")
    public ApiResponse<WithdrawView> withdraw(@Valid @RequestBody WithdrawRequest req) {
        return ApiResponse.ok(walletService.applyWithdrawView(CurrentUser.userId(), req));
    }

    /** 我的提现单分页 */
    @GetMapping("/withdrawals")
    public ApiResponse<PageResult<WithdrawView>> withdrawals(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(walletService.withdrawalsPage(CurrentUser.userId(), page, size));
    }
}
