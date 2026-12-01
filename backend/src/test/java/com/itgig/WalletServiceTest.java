package com.itgig;

import com.itgig.common.BusinessException;
import com.itgig.domain.entity.Wallet;
import com.itgig.domain.entity.WalletTransaction;
import com.itgig.domain.entity.WithdrawalRequest;
import com.itgig.domain.enums.TransactionStatus;
import com.itgig.domain.enums.TransactionType;
import com.itgig.domain.enums.TxnDirection;
import com.itgig.domain.enums.WithdrawMethod;
import com.itgig.domain.enums.WithdrawStatus;
import com.itgig.domain.enums.Role;
import com.itgig.dto.WalletDtos.WithdrawRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SPEC §9-③：WalletServiceTest（余额不足/负数拒绝/账本条数）。
 * 覆盖 §5.6 提现全链路：申请即冻结 → 审核出金 / 驳回退回，
 * 以及账本不变量（金额非负、余额与冻结永不为负、每步资金动作恰一条账本）。
 * <p>AMENDMENT v2.2 起，提现额外受 §11.4.5「已实名」前置约束（未实名 → 2003），
 * 因此除门槛用例外，各链路用例先经 {@code verifyRealname(uid)} 打通合规前置。
 */
class WalletServiceTest extends BaseIntegrationTest {

    private Wallet walletOf(Long uid) {
        return walletRepository.findByUserId(uid).orElseThrow();
    }

    /** 用户维度账本（按 id 升序）。测试库数据量小，内存过滤足够且不动生产仓储。 */
    private List<WalletTransaction> txnsOf(Long uid) {
        return txnRepository.findAll().stream()
                .filter(t -> uid.equals(t.getUserId()))
                .sorted(Comparator.comparing(WalletTransaction::getId))
                .toList();
    }

    private WithdrawRequest wreq(String amount) {
        return new WithdrawRequest(new BigDecimal(amount), WithdrawMethod.ALIPAY,
                "alipay-test@example.com", "测试提现人");
    }

    @Test
    @DisplayName("负数点数入账被拒 1002，事务回滚后钱包与账本均无变化")
    void negativeAmountRejected() {
        Long uid = register(username(), List.of(Role.CLIENT));
        BusinessException e = assertThrows(BusinessException.class,
                () -> walletService.recharge(uid, new BigDecimal("-100"), "TEST:RECHARGE"));
        assertEquals(1002, e.getErrorCode().getCode());
        assertTrue(e.getMessage().contains("充值点数必须为正数"), "实际: " + e.getMessage());
        // recharge 为 @Transactional：record 抛错即整体回滚，余额不被负数污染
        Wallet w = walletOf(uid);
        assertEquals(0, BigDecimal.ZERO.compareTo(w.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(w.getFrozenAmount()));
        assertEquals(0L, txnRepository.countByUserId(uid));
    }

    @Test
    @DisplayName("余额不足冻结 5002：提示需先充值，且不产生任何账本")
    void freezeOverBalanceRejected() {
        Long uid = register(username(), List.of(Role.CLIENT));
        BusinessException e = assertThrows(BusinessException.class,
                () -> walletService.freezeEscrow(uid, new BigDecimal("100"), 999999L));
        assertEquals(5002, e.getErrorCode().getCode());
        assertTrue(e.getMessage().contains("余额不足，需先充值"), "实际: " + e.getMessage());
        Wallet w = walletOf(uid);
        assertEquals(0, BigDecimal.ZERO.compareTo(w.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(w.getFrozenAmount()));
        assertEquals(0L, txnRepository.countByUserId(uid));
    }

    @Test
    @DisplayName("充值（沙箱）：余额增加且恰写一条 RECHARGE/IN/SUCCESS 账本")
    void rechargeWritesSingleLedgerRow() {
        Long uid = register(username(), List.of(Role.CLIENT));
        walletService.recharge(uid, new BigDecimal("500.5"), "TEST:RECHARGE");
        Wallet w = walletOf(uid);
        assertEquals(0, new BigDecimal("500.50").compareTo(w.getBalance()));
        List<WalletTransaction> txns = txnsOf(uid);
        assertEquals(1, txns.size(), "一次充值应恰有一条账本");
        WalletTransaction t = txns.get(0);
        assertEquals(TransactionType.RECHARGE, t.getType());
        assertEquals(TxnDirection.IN, t.getDirection());
        assertEquals(TransactionStatus.SUCCESS, t.getStatus());
        assertEquals(0, new BigDecimal("500.50").compareTo(t.getAmount()));
        assertEquals(0, new BigDecimal("500.50").compareTo(t.getBalanceAfter()));
        assertNotNull(t.getTxnNo(), "账本流水号必须自动生成");
    }

    @Test
    @DisplayName("提现门槛：未实名 2003；低于 1000 资源点 5004；超出余额 5002；钱包不被触碰")
    void withdrawThresholdAndInsufficientBalance() {
        Long uid = register(username(), List.of(Role.DEVELOPER));
        walletService.recharge(uid, new BigDecimal("3000"), "TEST:RECHARGE");

        // §11.4.5 第一道前置：实名门槛。金额合法（>=1000 且 <=balance）也必须被拦，
        // 用于证明 5004/5002 之外的 2003 与资金无关、只与 realnameStatus 有关。
        BusinessException gate = assertThrows(BusinessException.class,
                () -> walletService.applyWithdraw(uid, wreq("2000")));
        assertEquals(2003, gate.getErrorCode().getCode());
        assertTrue(gate.getMessage().contains("请先完成实名认证后再申请提现"), "实际: " + gate.getMessage());
        Wallet gated = walletOf(uid);
        assertEquals(0, new BigDecimal("3000.00").compareTo(gated.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(gated.getFrozenAmount()));

        // 补齐实名后，才轮到金额维度的 5004 / 5002
        verifyRealname(uid);

        BusinessException min = assertThrows(BusinessException.class,
                () -> walletService.applyWithdraw(uid, wreq("500")));
        assertEquals(5004, min.getErrorCode().getCode());
        assertTrue(min.getMessage().contains("单笔提现不得低于 1000.00 资源点"), "实际: " + min.getMessage());

        BusinessException poor = assertThrows(BusinessException.class,
                () -> walletService.applyWithdraw(uid, wreq("99999")));
        assertEquals(5002, poor.getErrorCode().getCode());
        assertTrue(poor.getMessage().contains("可提现余额不足"), "实际: " + poor.getMessage());

        // 三次非法申请都被拦在资金动作与写账本之前：仍只有充值那一条
        Wallet w = walletOf(uid);
        assertEquals(0, new BigDecimal("3000.00").compareTo(w.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(w.getFrozenAmount()));
        assertEquals(1L, txnRepository.countByUserId(uid));
    }

    @Test
    @DisplayName("提现申请→审核通过：冻结→出金，账本三条，重复审核 5001")
    void withdrawApplyThenApprove() {
        Long uid = register(username(), List.of(Role.DEVELOPER));
        verifyRealname(uid);
        walletService.recharge(uid, new BigDecimal("10000"), "TEST:RECHARGE");

        WithdrawalRequest wr = walletService.applyWithdraw(uid, wreq("5000"));
        assertEquals(WithdrawStatus.PENDING, wr.getStatus());
        assertNotNull(wr.getTxnNo(), "提现单应回填冻结流水号");
        assertNull(wr.getAdminId());
        // §11.4.5：提现单落汇率快照（兜底 rate=10）与 amount_cny = 5000/10 = 500.00
        assertEquals(0, new BigDecimal("10.00").compareTo(wr.getExchangeRate()));
        assertEquals(0, new BigDecimal("500.00").compareTo(wr.getAmountCny()));
        Wallet frozen = walletOf(uid);
        assertEquals(0, new BigDecimal("5000.00").compareTo(frozen.getBalance()));
        assertEquals(0, new BigDecimal("5000.00").compareTo(frozen.getFrozenAmount()));
        List<WalletTransaction> afterApply = txnsOf(uid);
        assertEquals(2, afterApply.size(), "充值 + 提现冻结各一条");
        WalletTransaction hold = afterApply.get(1);
        assertEquals(TransactionType.WITHDRAW_HOLD, hold.getType());
        assertEquals(TxnDirection.OUT, hold.getDirection());
        assertEquals(TransactionStatus.PENDING, hold.getStatus());

        WithdrawalRequest approved = walletService.approveWithdraw(wr.getId(), adminId(), "资料无误");
        assertEquals(WithdrawStatus.APPROVED, approved.getStatus());
        assertEquals(adminId(), approved.getAdminId());
        assertNotNull(approved.getProcessedAt());
        Wallet done = walletOf(uid);
        assertEquals(0, new BigDecimal("5000.00").compareTo(done.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(done.getFrozenAmount()));
        // §11.4.2：充值到账即计 total_expense（10000），提现出金再计 5000 → 累计 15000
        assertEquals(0, new BigDecimal("15000.00").compareTo(done.getTotalExpense()));
        List<WalletTransaction> afterApprove = txnsOf(uid);
        assertEquals(3, afterApprove.size());
        WalletTransaction out = afterApprove.get(2);
        assertEquals(TransactionType.WITHDRAW, out.getType());
        assertEquals(TxnDirection.OUT, out.getDirection());
        assertEquals(TransactionStatus.SUCCESS, out.getStatus());

        // 已处理单据不可重复审核（§5.6）
        BusinessException twice = assertThrows(BusinessException.class,
                () -> walletService.approveWithdraw(wr.getId(), adminId(), "再试一次"));
        assertEquals(5001, twice.getErrorCode().getCode());
        assertTrue(twice.getMessage().contains("该提现单已处理"), "实际: " + twice.getMessage());

        BusinessException unknown = assertThrows(BusinessException.class,
                () -> walletService.approveWithdraw(987654L, adminId(), null));
        assertEquals(3001, unknown.getErrorCode().getCode());
        assertTrue(unknown.getMessage().contains("提现单不存在"), "实际: " + unknown.getMessage());
    }

    @Test
    @DisplayName("提现实名门槛可解除：同一账号实名后原金额立即可提（AMENDMENT v2.2）")
    void withdrawGateLiftsAfterRealname() {
        Long uid = register(username(), List.of(Role.DEVELOPER));
        walletService.recharge(uid, new BigDecimal("10000"), "TEST:RECHARGE");

        BusinessException before = assertThrows(BusinessException.class,
                () -> walletService.applyWithdraw(uid, wreq("5000")));
        assertEquals(2003, before.getErrorCode().getCode());
        assertEquals(1L, txnRepository.countByUserId(uid), "被拦下的提现不允许留下冻结流水");

        verifyRealname(uid);
        WithdrawalRequest ok = walletService.applyWithdraw(uid, wreq("5000"));
        assertEquals(WithdrawStatus.PENDING, ok.getStatus());
        Wallet w = walletOf(uid);
        assertEquals(0, new BigDecimal("5000.00").compareTo(w.getBalance()));
        assertEquals(0, new BigDecimal("5000.00").compareTo(w.getFrozenAmount()));
        assertEquals(2L, txnRepository.countByUserId(uid), "充值 + 提现冻结");
    }

    @Test
    @DisplayName("提现申请→审核驳回：原路退回余额，账本三条")
    void withdrawApplyThenReject() {
        Long uid = register(username(), List.of(Role.DEVELOPER));
        verifyRealname(uid);
        walletService.recharge(uid, new BigDecimal("10000"), "TEST:RECHARGE");
        WithdrawalRequest wr = walletService.applyWithdraw(uid, wreq("5000"));

        WithdrawalRequest rejected = walletService.rejectWithdraw(wr.getId(), adminId(), "账户信息存疑");
        assertEquals(WithdrawStatus.REJECTED, rejected.getStatus());
        Wallet w = walletOf(uid);
        assertEquals(0, new BigDecimal("10000.00").compareTo(w.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(w.getFrozenAmount()));
        // 冻结未计支出、驳回原路退回；§11.4.2 下 total_expense 仅剩充值累计 10000
        assertEquals(0, new BigDecimal("10000.00").compareTo(w.getTotalExpense()));
        List<WalletTransaction> txns = txnsOf(uid);
        assertEquals(3, txns.size(), "充值 + 冻结 + 驳回退回各一条");
        WalletTransaction back = txns.get(2);
        assertEquals(TransactionType.WITHDRAW_REJECT_RETURN, back.getType());
        assertEquals(TxnDirection.IN, back.getDirection());
        assertEquals(TransactionStatus.SUCCESS, back.getStatus());

        // 驳回后同样不可再审核
        BusinessException e = assertThrows(BusinessException.class,
                () -> walletService.rejectWithdraw(wr.getId(), adminId(), "再驳一次"));
        assertEquals(5001, e.getErrorCode().getCode());
    }
}
