package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.User;
import com.itgig.domain.entity.Wallet;
import com.itgig.domain.entity.WalletTransaction;
import com.itgig.domain.entity.WithdrawalRequest;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.TransactionStatus;
import com.itgig.domain.enums.TransactionType;
import com.itgig.domain.enums.TxnDirection;
import com.itgig.domain.enums.WithdrawStatus;
import com.itgig.dto.WalletDtos.ExchangeRateView;
import com.itgig.dto.WalletDtos.TransactionView;
import com.itgig.dto.WalletDtos.WalletView;
import com.itgig.dto.WalletDtos.WithdrawRequest;
import com.itgig.dto.WalletDtos.WithdrawView;
import com.itgig.repository.UserRepository;
import com.itgig.repository.WalletRepository;
import com.itgig.repository.WalletTransactionRepository;
import com.itgig.repository.WithdrawalRequestRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 钱包与不可变账本（SPEC §4.8 / §4.9 / §5.2 账本不变量 / §5.6 提现 / §11 资源点体系）。
 *
 * AMENDMENT v2.1（§11.1）：所有金额字段的计量单位由「元」改为「资源点」，
 * 列名/字段名/冻结-放款-退款-仲裁守恒算法全部不变；人民币仅作为换算展示（toCny/toPoints）。
 *
 * 关键规则（注释即业务规则，全工程资金变动必须走本类）：
 * 1. wallet_transactions 只允许 INSERT，禁止 UPDATE/DELETE；每条记录快照写入后的
 *    balance_after / frozen_after，是对账与审计的唯一依据。
 * 2. 任何一次余额/冻结变更都必须与账本记录同一事务，且写完后断言
 *    balance >= 0 且 frozen >= 0，违反抛 5002 INSUFFICIENT_BALANCE。
 * 3. 同一项目的托管资金守恒：ESCROW_FREEZE 金额 == REFUND + SETTLE_INCOME + PLATFORM_FEE，
 *    违反抛 5003 ESCROW_IMBALANCE（HTTP 500）。
 * 4. 金额精度统一 BigDecimal 2 位、RoundingMode.HALF_UP；抽成率 4 位；点数↔元换算同样 HALF_UP 2 位。
 * 5. 旧「自助加钱」充值接口已删除（§11 第 4 条）；recharge() 仅作充值订单确认到账的入账原语。
 */
@Service
public class WalletService {

    /** 平台系统账号用户名（种子预建，PLATFORM_FEE 记账维度，SPEC §5.2） */
    public static final String PLATFORM_USERNAME = "platform";

    private static final DateTimeFormatter TXN_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository txnRepository;
    private final WithdrawalRequestRepository withdrawRepository;
    private final UserRepository userRepository;
    private final GrowthService growthService;
    private final PlatformSettingsService settingsService;

    public WalletService(WalletRepository walletRepository,
                         WalletTransactionRepository txnRepository,
                         WithdrawalRequestRepository withdrawRepository,
                         UserRepository userRepository,
                         GrowthService growthService,
                         PlatformSettingsService settingsService) {
        this.walletRepository = walletRepository;
        this.txnRepository = txnRepository;
        this.withdrawRepository = withdrawRepository;
        this.userRepository = userRepository;
        this.growthService = growthService;
        this.settingsService = settingsService;
    }

    /** 金额（资源点 / 人民币）统一保留 2 位（HALF_UP） */
    public static BigDecimal money(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
    }

    /** §11.4：toCny(points) = round(points / rate, 2)，HALF_UP */
    public static BigDecimal toCny(BigDecimal points, BigDecimal rate) {
        if (points == null || rate == null || rate.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return points.divide(rate, 2, RoundingMode.HALF_UP);
    }

    /** §11.4：toPoints(cny) = round(cny * rate, 2)，HALF_UP */
    public static BigDecimal toPoints(BigDecimal cny, BigDecimal rate) {
        return money((cny == null ? BigDecimal.ZERO : cny).multiply(rate == null ? BigDecimal.ZERO : rate));
    }

    /** 按平台当前汇率把点数折算为人民币 */
    public BigDecimal cnyNow(BigDecimal points) {
        return toCny(points, settingsService.exchangeRate());
    }

    // ------------------------------------------------------------------
    // 钱包初始化与读取
    // ------------------------------------------------------------------

    /** 注册时在同一事务内初始化钱包（修正旧项目"注册无事务、钱包缺失"缺陷） */
    @Transactional
    public Wallet getOrCreate(Long userId) {
        return walletRepository.findByUserId(userId).orElseGet(() -> {
            Wallet w = new Wallet();
            w.setUserId(userId);
            w.setBalance(BigDecimal.ZERO);
            w.setFrozenAmount(BigDecimal.ZERO);
            w.setTotalIncome(BigDecimal.ZERO);
            w.setTotalExpense(BigDecimal.ZERO);
            return walletRepository.save(w);
        });
    }

    @Transactional(readOnly = true)
    public Wallet require(Long userId) {
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "钱包不存在"));
    }

    /** 平台系统账号钱包（抽成收入记账维度） */
    @Transactional(readOnly = true)
    public Wallet platformWallet() {
        User platform = userRepository.findByUsername(PLATFORM_USERNAME)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR,
                        "平台系统账号缺失（username=platform），请检查种子数据"));
        return require(platform.getId());
    }

    @Transactional(readOnly = true)
    public Long platformUserId() {
        return userRepository.findByUsername(PLATFORM_USERNAME)
                .map(User::getId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "平台系统账号缺失"));
    }

    // ------------------------------------------------------------------
    // 账本原语
    // ------------------------------------------------------------------

    /**
     * 写一条不可变账本，并对钱包做不变量断言。
     * 调用前必须已经把 balance/frozen 等字段改好，本方法只负责快照与校验。
     */
    @Transactional
    public WalletTransaction record(Wallet wallet,
                                   TransactionType type,
                                   TxnDirection direction,
                                   TransactionStatus status,
                                   BigDecimal amount,
                                   Long projectId,
                                   String refType,
                                   Long refId,
                                   String remark) {
        BigDecimal amt = money(amount);
        if (amt.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "账本金额不得为负");
        }
        assertInvariants(wallet);
        WalletTransaction t = new WalletTransaction();
        t.setTxnNo(nextTxnNo());
        t.setUserId(wallet.getUserId());
        t.setWallet(wallet);
        t.setType(type);
        t.setStatus(status);
        t.setDirection(direction);
        t.setAmount(amt);
        t.setBalanceAfter(money(wallet.getBalance()));
        t.setFrozenAfter(money(wallet.getFrozenAmount()));
        t.setProjectId(projectId);
        t.setRefType(refType);
        t.setRefId(refId);
        t.setRemark(remark);
        return txnRepository.save(t);
    }

    /** balance >= 0 且 frozen >= 0（SPEC §5.2 账本守恒不变量，违反 5002） */
    private void assertInvariants(Wallet wallet) {
        if (wallet.getBalance().compareTo(BigDecimal.ZERO) < 0
                || wallet.getFrozenAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE,
                    "余额或冻结金额出现负值，操作已回滚");
        }
    }

    private String nextTxnNo() {
        return "TXN" + LocalDateTime.now().format(TXN_TIME_FMT)
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    // ------------------------------------------------------------------
    // §11.4.2 充值入账原语（仅供充值订单确认到账 / 种子数据调用，无 HTTP 自助入口）
    // ------------------------------------------------------------------

    /**
     * 充值到账入账：balance += points、total_expense += points（§11.4.2），
     * 账本 RECHARGE/IN，remark 由调用方给出规范格式：
     * 沙箱自助确认 = SANDBOX:WECHAT_QR:&lt;orderNo&gt;；管理员审核 = ADMIN:WECHAT_QR:&lt;orderNo&gt;（§11.3）。
     * 旧 POST /wallet/recharge 自助加钱接口已删除——点数只能在订单确认到账时进入钱包。
     */
    @Transactional
    public WalletTransaction recharge(Long userId, BigDecimal points, String remark) {
        Wallet wallet = getOrCreate(userId);
        BigDecimal amt = money(points);
        if (amt.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "充值点数必须为正数");
        }
        wallet.setBalance(wallet.getBalance().add(amt));
        wallet.setTotalExpense(wallet.getTotalExpense().add(amt));
        Wallet w = walletRepository.save(wallet);
        return record(w, TransactionType.RECHARGE, TxnDirection.IN, TransactionStatus.SUCCESS, amt,
                null, "recharge", null, remark);
    }

    // ------------------------------------------------------------------
    // §5.2 托管：冻结 / 放款 / 退款 / 仲裁分账
    // ------------------------------------------------------------------

    /**
     * 客户托管付款：校验 balance >= escrow，balance -= escrow、frozen += escrow，
     * 账本 ESCROW_FREEZE/OUT 一条。
     */
    @Transactional
    public Wallet freezeEscrow(Long clientId, BigDecimal escrow, Long projectId) {
        Wallet wallet = require(clientId);
        BigDecimal amt = money(escrow);
        if (wallet.getBalance().compareTo(amt) < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE,
                    "余额不足，需先充值 " + amt.toPlainString() + " 资源点");
        }
        wallet.setBalance(wallet.getBalance().subtract(amt));
        wallet.setFrozenAmount(wallet.getFrozenAmount().add(amt));
        // 累计净支出：托管付款即客户真实支出
        wallet.setTotalExpense(wallet.getTotalExpense().add(amt));
        Wallet w = walletRepository.save(wallet);
        record(w, TransactionType.ESCROW_FREEZE, TxnDirection.OUT, TransactionStatus.SUCCESS, amt,
                projectId, "project", projectId, "项目托管付款");
        return w;
    }

    /**
     * 验收放款（SPEC §5.2）：
     * 客户 frozen -= escrow（不动 balance）；开发者 balance/total_income += developerIncome
     * 并记 SETTLE_INCOME/IN；平台记 PLATFORM_FEE/OUT（user_id = 平台系统账号）；
     * 最后断言该项目托管资金守恒。
     */
    @Transactional
    public void settleOnAccept(Long clientId,
                               Long developerId,
                               BigDecimal escrow,
                               BigDecimal developerIncome,
                               BigDecimal platformFee,
                               Long projectId) {
        BigDecimal escrowAmt = money(escrow);
        BigDecimal incomeAmt = money(developerIncome);
        BigDecimal feeAmt = money(platformFee);

        Wallet client = require(clientId);
        if (client.getFrozenAmount().compareTo(escrowAmt) < 0) {
            throw new BusinessException(ErrorCode.ESCROW_IMBALANCE, "客户托管冻结金额不足");
        }
        client.setFrozenAmount(client.getFrozenAmount().subtract(escrowAmt));
        walletRepository.save(client);
        record(client, TransactionType.ESCROW_RELEASE, TxnDirection.OUT, TransactionStatus.SUCCESS,
                escrowAmt, projectId, "project", projectId, "验收放款：解冻托管资金");

        Wallet dev = getOrCreate(developerId);
        dev.setBalance(dev.getBalance().add(incomeAmt));
        dev.setTotalIncome(dev.getTotalIncome().add(incomeAmt));
        walletRepository.save(dev);
        record(dev, TransactionType.SETTLE_INCOME, TxnDirection.IN, TransactionStatus.SUCCESS,
                incomeAmt, projectId, "project", projectId, "项目结算收入");

        if (feeAmt.compareTo(BigDecimal.ZERO) > 0) {
            Wallet platform = platformWallet();
            // 平台账号仅记账，余额快照不变动（SPEC §5.2 只要求产生 PLATFORM_FEE 账本）
            record(platform, TransactionType.PLATFORM_FEE, TxnDirection.OUT, TransactionStatus.SUCCESS,
                    feeAmt, projectId, "project", projectId, "平台抽成收入");
        }
        assertEscrowConservation(projectId, escrowAmt);
    }

    /**
     * 取消退款（SPEC §5.2）：若已托管，客户 frozen -= escrow、balance += escrow，
     * 账本 REFUND/IN，platformFee = 0；未托管则无资金动作。
     */
    @Transactional
    public void refundEscrow(Long clientId, BigDecimal escrow, Long projectId) {
        Wallet client = require(clientId);
        BigDecimal amt = money(escrow);
        if (amt.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        if (client.getFrozenAmount().compareTo(amt) < 0) {
            throw new BusinessException(ErrorCode.ESCROW_IMBALANCE, "客户托管冻结金额不足，无法退款");
        }
        client.setFrozenAmount(client.getFrozenAmount().subtract(amt));
        client.setBalance(client.getBalance().add(amt));
        // 退款回冲累计净支出
        client.setTotalExpense(client.getTotalExpense().subtract(amt));
        walletRepository.save(client);
        record(client, TransactionType.REFUND, TxnDirection.IN, TransactionStatus.SUCCESS, amt,
                projectId, "project", projectId, "项目取消全额退款");
        assertEscrowConservation(projectId, amt);
    }

    /**
     * 纠纷仲裁分账（SPEC §5.2）：refund 退客户、release 付开发者、
     * 剩余 escrow - refund - release 作平台手续费；
     * 要求 refund + release <= escrow 且 refund + release + fee == escrow，违反 5003。
     */
    @Transactional
    public void arbitrate(Long clientId,
                          Long developerId,
                          BigDecimal escrow,
                          BigDecimal refund,
                          BigDecimal release,
                          Long projectId) {
        BigDecimal escrowAmt = money(escrow);
        BigDecimal refundAmt = money(refund);
        BigDecimal releaseAmt = money(release);
        if (refundAmt.compareTo(BigDecimal.ZERO) < 0 || releaseAmt.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "分账金额不得为负");
        }
        if (refundAmt.add(releaseAmt).compareTo(escrowAmt) > 0) {
            throw new BusinessException(ErrorCode.ESCROW_IMBALANCE,
                    "refundAmount + releaseAmount 不得超过托管金额 " + escrowAmt.toPlainString());
        }
        BigDecimal feeAmt = escrowAmt.subtract(refundAmt).subtract(releaseAmt);

        Wallet client = require(clientId);
        if (client.getFrozenAmount().compareTo(escrowAmt) < 0) {
            throw new BusinessException(ErrorCode.ESCROW_IMBALANCE, "客户托管冻结金额不足");
        }
        client.setFrozenAmount(client.getFrozenAmount().subtract(escrowAmt));
        if (refundAmt.compareTo(BigDecimal.ZERO) > 0) {
            client.setBalance(client.getBalance().add(refundAmt));
            client.setTotalExpense(client.getTotalExpense().subtract(refundAmt));
        }
        walletRepository.save(client);
        record(client, TransactionType.ESCROW_RELEASE, TxnDirection.OUT, TransactionStatus.SUCCESS,
                escrowAmt, projectId, "dispute", projectId, "纠纷仲裁：解冻托管资金");
        if (refundAmt.compareTo(BigDecimal.ZERO) > 0) {
            record(client, TransactionType.REFUND, TxnDirection.IN, TransactionStatus.SUCCESS,
                    refundAmt, projectId, "dispute", projectId, "纠纷仲裁退款");
        }

        if (releaseAmt.compareTo(BigDecimal.ZERO) > 0) {
            Wallet dev = getOrCreate(developerId);
            dev.setBalance(dev.getBalance().add(releaseAmt));
            dev.setTotalIncome(dev.getTotalIncome().add(releaseAmt));
            walletRepository.save(dev);
            record(dev, TransactionType.SETTLE_INCOME, TxnDirection.IN, TransactionStatus.SUCCESS,
                    releaseAmt, projectId, "dispute", projectId, "纠纷仲裁结算收入");
        }

        if (feeAmt.compareTo(BigDecimal.ZERO) > 0) {
            Wallet platform = platformWallet();
            record(platform, TransactionType.PLATFORM_FEE, TxnDirection.OUT, TransactionStatus.SUCCESS,
                    feeAmt, projectId, "dispute", projectId, "纠纷仲裁平台手续费");
        }
        assertEscrowConservation(projectId, escrowAmt);
    }

    /**
     * 项目托管资金守恒断言（SPEC §5.2）：
     * REFUND + SETTLE_INCOME + PLATFORM_FEE == ESCROW_FREEZE，违反抛 5003。
     */
    @Transactional(readOnly = true)
    public void assertEscrowConservation(Long projectId, BigDecimal escrow) {
        BigDecimal expected = money(escrow);
        BigDecimal out = BigDecimal.ZERO;
        for (WalletTransaction t : txnRepository.findByProjectId(projectId)) {
            TransactionType type = t.getType();
            if (type == TransactionType.REFUND
                    || type == TransactionType.SETTLE_INCOME
                    || type == TransactionType.PLATFORM_FEE) {
                out = out.add(t.getAmount());
            }
        }
        if (money(out).compareTo(expected) != 0) {
            throw new BusinessException(ErrorCode.ESCROW_IMBALANCE,
                    "托管金额不守恒：已分配 " + money(out).toPlainString() + "，托管 " + expected.toPlainString());
        }
    }

    /** 该项目是否已托管付款（存在 ESCROW_FREEZE 账本） */
    @Transactional(readOnly = true)
    public boolean isFunded(Long projectId) {
        return txnRepository.findByProjectId(projectId).stream()
                .anyMatch(t -> t.getType() == TransactionType.ESCROW_FREEZE);
    }

    /** 该项目的托管冻结金额（未托管返回 0） */
    @Transactional(readOnly = true)
    public BigDecimal frozenAmountOf(Long projectId) {
        return txnRepository.findByProjectId(projectId).stream()
                .filter(t -> t.getType() == TransactionType.ESCROW_FREEZE)
                .map(WalletTransaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ------------------------------------------------------------------
    // §5.6 + §11.4.5 提现（资源点换回）：申请冻结 → 审核出金 / 驳回退回
    // ------------------------------------------------------------------

    /**
     * §11.4.5：points >= withdraw.min.amount（资源点）且 <= balance，且**必须已实名**；
     * 资金动作与 v2.0 §5.6 完全一致（按资源点冻结），提现单额外存汇率快照与 amount_cny。
     * <p>实名门槛（AMENDMENT v2.2 补齐）：提现是资金出金的唯一出口，与投标同源受
     * {@code realnameStatus=VERIFIED} 约束（SPEC §74 / §11.9 合规边界）——未实名账号
     * 只允许充值与消费，不允许把资源点换回人民币，否则「提现单填写的 realName」
     * 与账号实名信息无任何一致性校验，形成洗钱式绕过。→ 2003 REALNAME_REQUIRED。
     */
    @Transactional
    public WithdrawalRequest applyWithdraw(Long userId, WithdrawRequest req) {
        BigDecimal amt = money(req.points());
        BigDecimal min = money(settingsService.withdrawMinAmount());
        if (amt.compareTo(min) < 0) {
            throw new BusinessException(ErrorCode.WITHDRAW_BELOW_MIN,
                    "单笔提现不得低于 " + min.toPlainString() + " 资源点");
        }
        User u = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在"));
        if (u.getRealnameStatus() != RealnameStatus.VERIFIED) {
            throw new BusinessException(ErrorCode.REALNAME_REQUIRED, "请先完成实名认证后再申请提现");
        }
        Wallet wallet = require(userId);
        if (wallet.getBalance().compareTo(amt) < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE, "可提现余额不足");
        }
        wallet.setBalance(wallet.getBalance().subtract(amt));
        wallet.setFrozenAmount(wallet.getFrozenAmount().add(amt));
        Wallet w = walletRepository.save(wallet);

        BigDecimal rate = money(settingsService.exchangeRate());
        WithdrawalRequest wr = new WithdrawalRequest();
        wr.setUserId(userId);
        wr.setAmount(amt);
        wr.setExchangeRate(rate);
        wr.setAmountCny(toCny(amt, rate));
        wr.setMethod(req.method());
        wr.setAccountInfo(req.accountInfo());
        wr.setRealName(req.realName());
        wr.setStatus(WithdrawStatus.PENDING);
        WithdrawalRequest saved = withdrawRepository.save(wr);

        WalletTransaction txn = record(w, TransactionType.WITHDRAW_HOLD, TxnDirection.OUT,
                TransactionStatus.PENDING, amt, null, "withdrawal", saved.getId(),
                "提现申请冻结：" + req.method().getLabel());
        saved.setTxnNo(txn.getTxnNo());
        return withdrawRepository.save(saved);
    }

    /**
     * 审核通过：frozen -= amount，账本 WITHDRAW/OUT 且状态 SUCCESS（真正出金），
     * 提现单 APPROVED，累计净支出增加。
     */
    @Transactional
    public WithdrawalRequest approveWithdraw(Long withdrawalId, Long adminId, String remark) {
        WithdrawalRequest wr = requireWithdrawal(withdrawalId);
        if (wr.getStatus() != WithdrawStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "该提现单已处理");
        }
        Wallet wallet = require(wr.getUserId());
        BigDecimal amt = money(wr.getAmount());
        if (wallet.getFrozenAmount().compareTo(amt) < 0) {
            throw new BusinessException(ErrorCode.ESCROW_IMBALANCE, "冻结金额与提现单不一致");
        }
        wallet.setFrozenAmount(wallet.getFrozenAmount().subtract(amt));
        wallet.setTotalExpense(wallet.getTotalExpense().add(amt));
        Wallet w = walletRepository.save(wallet);
        record(w, TransactionType.WITHDRAW, TxnDirection.OUT, TransactionStatus.SUCCESS, amt,
                null, "withdrawal", wr.getId(), "提现出金：" + wr.getMethod().getLabel());
        wr.setStatus(WithdrawStatus.APPROVED);
        wr.setAdminId(adminId);
        wr.setAdminRemark(remark);
        wr.setProcessedAt(LocalDateTime.now());
        return withdrawRepository.save(wr);
    }

    /** 审核驳回：frozen -= amount、balance += amount，账本 WITHDRAW_REJECT_RETURN/IN */
    @Transactional
    public WithdrawalRequest rejectWithdraw(Long withdrawalId, Long adminId, String reason) {
        WithdrawalRequest wr = requireWithdrawal(withdrawalId);
        if (wr.getStatus() != WithdrawStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "该提现单已处理");
        }
        Wallet wallet = require(wr.getUserId());
        BigDecimal amt = money(wr.getAmount());
        if (wallet.getFrozenAmount().compareTo(amt) < 0) {
            throw new BusinessException(ErrorCode.ESCROW_IMBALANCE, "冻结金额与提现单不一致");
        }
        wallet.setFrozenAmount(wallet.getFrozenAmount().subtract(amt));
        wallet.setBalance(wallet.getBalance().add(amt));
        Wallet w = walletRepository.save(wallet);
        record(w, TransactionType.WITHDRAW_REJECT_RETURN, TxnDirection.IN, TransactionStatus.SUCCESS, amt,
                null, "withdrawal", wr.getId(), "提现驳回退回：" + (reason == null ? "" : reason));
        wr.setStatus(WithdrawStatus.REJECTED);
        wr.setAdminId(adminId);
        wr.setAdminRemark(reason);
        wr.setProcessedAt(LocalDateTime.now());
        return withdrawRepository.save(wr);
    }

    private WithdrawalRequest requireWithdrawal(Long id) {
        return withdrawRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "提现单不存在"));
    }

    // ------------------------------------------------------------------
    // 视图组装
    // ------------------------------------------------------------------

    /** §11.5 公共换算接口数据：GET /api/wallet/exchange-rate */
    @Transactional(readOnly = true)
    public ExchangeRateView exchangeRateInfo() {
        return new ExchangeRateView(money(settingsService.exchangeRate()), "资源点", "¥",
                money(settingsService.rechargeMin()), money(settingsService.withdrawMinAmount()),
                settingsService.rechargeOptionsList(), settingsService.wechatQrUrl(),
                settingsService.sandboxAutoConfirm());
    }

    /** §6.7 提现申请：申请即冻结，返回提现单视图（手续费按当前等级费率展示） */
    @Transactional
    public WithdrawView applyWithdrawView(Long userId, WithdrawRequest req) {
        WithdrawalRequest wr = applyWithdraw(userId, req);
        BigDecimal feeRate = growthService.withdrawFeeRate(growthService.levelOfUser(userId));
        return toView(wr, feeRate);
    }

    /**
     * WalletView（SPEC §6.7 + §11.5）：金额字段单位=资源点；可提现金额 = 余额；
     * 手续费率按等级权益（§5.4）；追加汇率与人民币换算展示字段。
     */
    @Transactional(readOnly = true)
    public WalletView view(Long userId) {
        Wallet wallet = getOrCreate(userId);
        int level = growthService.levelOfUser(userId);
        BigDecimal feeRate = growthService.withdrawFeeRate(level);
        BigDecimal rate = money(settingsService.exchangeRate());
        return new WalletView(money(wallet.getBalance()),
                money(wallet.getFrozenAmount()),
                money(wallet.getTotalIncome()),
                money(wallet.getTotalExpense()),
                money(wallet.getBalance()),
                growthService.levelName(level),
                feeRate,
                growthService.feeDiscountLabel(level),
                rate,
                toCny(wallet.getBalance(), rate),
                toCny(wallet.getFrozenAmount(), rate),
                "POINT",
                "资源点");
    }

    /**
     * TransactionView 分页（可按 type 过滤）。
     * userId 为 null 表示管理员查全平台流水；只读审计查询不应产生副作用，
     * 因此不能对不存在的 userId 调 getOrCreate 去建钱包。
     */
    @Transactional(readOnly = true)
    public PageResult<TransactionView> transactions(Long userId, TransactionType type, int page, int size) {
        final Wallet wallet = userId == null ? null : walletRepository.findByUserId(userId).orElse(null);
        Specification<WalletTransaction> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (wallet != null) {
                ps.add(cb.equal(root.get("wallet"), wallet));
            } else if (userId != null) {
                // 指定了用户但该用户没有钱包 → 不可能有流水，返回空集而不是报错
                ps.add(cb.disjunction());
            }
            if (type != null) {
                ps.add(cb.equal(root.get("type"), type));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        BigDecimal rate = money(settingsService.exchangeRate());
        Page<WalletTransaction> result = txnRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), clampSize(size), Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, t -> toView(t, rate));
    }

    /**
     * 本人提现单分页（SPEC §6.7 GET /api/wallet/withdrawals 要求分页 WithdrawView）。
     */
    @Transactional(readOnly = true)
    public PageResult<WithdrawView> withdrawalsPage(Long userId, int page, int size) {
        BigDecimal feeRate = growthService.withdrawFeeRate(growthService.levelOfUser(userId));
        Page<WithdrawalRequest> result = withdrawRepository.findByUserIdOrderByIdDesc(
                userId, PageRequest.of(Math.max(page, 0), clampSize(size)));
        return PageResult.of(result, wr -> toView(wr, feeRate));
    }

    /**
     * 本人提现单列表（SPEC §6.7 GET /api/wallet/withdrawals）：倒序返回，
     * 手续费按当前等级费率推导展示值。
     */
    @Transactional(readOnly = true)
    public List<WithdrawView> withdrawals(Long userId) {
        BigDecimal feeRate = growthService.withdrawFeeRate(growthService.levelOfUser(userId));
        return withdrawRepository.findByUserIdOrderByIdDesc(userId).stream()
                .map(wr -> toView(wr, feeRate))
                .collect(java.util.stream.Collectors.toList());
    }

    /** TransactionView（§11.5）：amount 单位=资源点；amountCny 为按传入汇率的展示换算值 */
    public static TransactionView toView(WalletTransaction t, BigDecimal rate) {
        return new TransactionView(t.getId(), t.getTxnNo(), t.getType(), t.getType().getLabel(),
                t.getDirection(), money(t.getAmount()), money(t.getBalanceAfter()), money(t.getFrozenAfter()),
                t.getStatus().name(), t.getRemark(), t.getProjectId(), t.getCreatedAt(),
                toCny(t.getAmount(), rate));
    }

    /**
     * WithdrawView（§11.5 新契约）：points/feePoints/actualPoints 为资源点口径；
     * exchangeRate/amountCny 取提现单快照，actualCny 按快照汇率推导。
     * 说明（对 SPEC §5.6 的忠实实现）：账本只按提现全额（点数）出金，手续费在展示与线下打款口径中体现，
     * SPEC 未定义手续费的独立账本动作，故不额外产生流水，避免破坏资金守恒。
     */
    public static WithdrawView toView(WithdrawalRequest wr, BigDecimal feeRate) {
        BigDecimal points = money(wr.getAmount());
        BigDecimal fee = money(points.multiply(feeRate == null ? BigDecimal.ZERO : feeRate));
        BigDecimal actualPoints = money(points.subtract(fee));
        BigDecimal rate = wr.getExchangeRate();
        BigDecimal amountCny = wr.getAmountCny() != null ? money(wr.getAmountCny())
                : (rate == null ? null : toCny(points, rate));
        BigDecimal actualCny = rate == null ? null : toCny(actualPoints, rate);
        return new WithdrawView(wr.getId(), points, fee, actualPoints,
                rate == null ? null : money(rate), amountCny, actualCny,
                wr.getMethod(), wr.getMethod().getLabel(), wr.getAccountInfo(),
                wr.getRealName(), wr.getStatus(), wr.getStatus().getLabel(),
                wr.getTxnNo(), wr.getAdminRemark(), wr.getCreatedAt(), wr.getProcessedAt());
    }

    static int clampSize(int size) {
        if (size <= 0) {
            return 20;
        }
        return Math.min(size, 100);
    }
}
