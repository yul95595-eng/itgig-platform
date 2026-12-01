package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.RechargeOrder;
import com.itgig.domain.enums.RechargeOrderStatus;
import com.itgig.dto.WalletDtos.RechargeOrderView;
import com.itgig.repository.RechargeOrderRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * SPEC §11.4 资源点充值订单（AMENDMENT v2.1 核心服务）。
 *
 * 状态机：PENDING →(沙箱确认/管理员审核)→ PAID；PENDING →(驳回)→ REJECTED；PENDING →(用户关闭)→ CLOSED。
 * 关键诚实性规则：
 * 1. 创建订单【只落单，不动钱包、不写账本】——钱还没进来（对旧"凭空加钱"缺陷的正面修正）。
 * 2. 点数只能在「沙箱自助确认」或「管理员审核通过」时经 WalletService.recharge 原语入账，
 *    账本 RECHARGE/IN 的 remark 固定为 SANDBOX:WECHAT_QR:&lt;orderNo&gt; / ADMIN:WECHAT_QR:&lt;orderNo&gt;。
 * 3. 汇率快照：下单时锁定 point.exchange.rate，管理员其后改汇率不影响历史订单的元/点自洽。
 * 4. 幂等：非 PENDING 的订单再次确认/关闭一律 409；沙箱关闭时自助确认返回 409 / 5008。
 */
@Service
public class RechargeOrderService {

    public static final String CONFIRMED_BY_USER_SANDBOX = "USER_SANDBOX";
    public static final String CONFIRMED_BY_ADMIN = "ADMIN";
    public static final String PAY_CHANNEL = "WECHAT_QR";

    private static final DateTimeFormatter ORDER_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final RechargeOrderRepository orderRepository;
    private final WalletService walletService;
    private final PlatformSettingsService settingsService;

    public RechargeOrderService(RechargeOrderRepository orderRepository,
                                WalletService walletService,
                                PlatformSettingsService settingsService) {
        this.orderRepository = orderRepository;
        this.walletService = walletService;
        this.settingsService = settingsService;
    }

    // ------------------------------------------------------------------
    // §11.4.1 创建充值订单（不动钱包、不写账本）
    // ------------------------------------------------------------------

    @Transactional
    public RechargeOrder create(Long userId, BigDecimal pointsRaw) {
        BigDecimal points = WalletService.money(pointsRaw);
        BigDecimal min = WalletService.money(settingsService.rechargeMin());
        if (points.compareTo(BigDecimal.ZERO) <= 0 || points.compareTo(min) < 0) {
            throw new BusinessException(ErrorCode.INVALID_RECHARGE_AMOUNT,
                    "单笔充值不得低于 " + min.toPlainString() + " 资源点");
        }
        BigDecimal rate = WalletService.money(settingsService.exchangeRate());
        RechargeOrder o = new RechargeOrder();
        o.setOrderNo(nextOrderNo());
        o.setUserId(userId);
        o.setPoints(points);
        o.setExchangeRate(rate);
        o.setAmountCny(WalletService.toCny(points, rate));
        o.setStatus(RechargeOrderStatus.PENDING);
        o.setPayChannel(PAY_CHANNEL);
        o.setQrUrl(settingsService.wechatQrUrl());
        return orderRepository.save(o);
    }

    // ------------------------------------------------------------------
    // §11.4.2 沙箱自助确认到账（幂等：非 PENDING 一律 409）
    // ------------------------------------------------------------------

    @Transactional
    public RechargeOrder confirmBySandbox(Long userId, Long orderId) {
        RechargeOrder o = require(orderId);
        if (!o.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "只能确认本人的充值订单");
        }
        if (!settingsService.sandboxAutoConfirm()) {
            throw new BusinessException(ErrorCode.RECHARGE_SANDBOX_DISABLED);
        }
        return settle(o, CONFIRMED_BY_USER_SANDBOX, "SANDBOX:WECHAT_QR:");
    }

    // ------------------------------------------------------------------
    // §11.4.3 管理员审核
    // ------------------------------------------------------------------

    @Transactional
    public RechargeOrder approveByAdmin(Long orderId) {
        RechargeOrder o = require(orderId);
        return settle(o, CONFIRMED_BY_ADMIN, "ADMIN:WECHAT_QR:");
    }

    @Transactional
    public RechargeOrder rejectByAdmin(Long orderId, String remark) {
        RechargeOrder o = require(orderId);
        if (o.getStatus() != RechargeOrderStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "仅待支付订单可被驳回，当前状态：" + o.getStatus().getLabel());
        }
        o.setStatus(RechargeOrderStatus.REJECTED);
        o.setNote(remark);
        return orderRepository.save(o);
    }

    // ------------------------------------------------------------------
    // §11.4.4 用户主动关闭（仅 PENDING 且本人）
    // ------------------------------------------------------------------

    @Transactional
    public RechargeOrder cancel(Long userId, Long orderId) {
        RechargeOrder o = require(orderId);
        if (!o.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "只能关闭本人的充值订单");
        }
        if (o.getStatus() != RechargeOrderStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "仅待支付订单可被关闭，当前状态：" + o.getStatus().getLabel());
        }
        o.setStatus(RechargeOrderStatus.CLOSED);
        return orderRepository.save(o);
    }

    /** 到账核心：入账 + 订单终态。前置统一校验 PENDING（幂等二次确认走 5001/409）。 */
    private RechargeOrder settle(RechargeOrder o, String confirmedBy, String remarkPrefix) {
        if (o.getStatus() != RechargeOrderStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "仅待支付订单可确认到账，当前状态：" + o.getStatus().getLabel());
        }
        walletService.recharge(o.getUserId(), o.getPoints(), remarkPrefix + o.getOrderNo());
        o.setStatus(RechargeOrderStatus.PAID);
        o.setConfirmedBy(confirmedBy);
        o.setPaidAt(LocalDateTime.now());
        return orderRepository.save(o);
    }

    public RechargeOrder require(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "充值订单不存在"));
    }

    // ------------------------------------------------------------------
    // 查询与视图
    // ------------------------------------------------------------------

    /** 本人充值订单分页（status 可选） */
    @Transactional(readOnly = true)
    public PageResult<RechargeOrderView> listForUser(Long userId, RechargeOrderStatus status,
                                                     int page, int size) {
        Specification<RechargeOrder> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("userId"), userId));
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<RechargeOrder> result = orderRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0),
                        Math.min(Math.max(size, 1), 100),
                        Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, RechargeOrderService::toView);
    }

    public static RechargeOrderView toView(RechargeOrder o) {
        return new RechargeOrderView(o.getId(), o.getOrderNo(),
                WalletService.money(o.getPoints()),
                WalletService.money(o.getExchangeRate()),
                WalletService.money(o.getAmountCny()),
                o.getStatus(), o.getStatus().getLabel(), o.getPayChannel(),
                o.getQrUrl(), o.getNote(), o.getConfirmedBy(),
                o.getPaidAt(), o.getCreatedAt());
    }

    private String nextOrderNo() {
        return "RC" + LocalDateTime.now().format(ORDER_TIME_FMT)
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }
}
