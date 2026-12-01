package com.itgig;

import com.itgig.common.BusinessException;
import com.itgig.domain.entity.Wallet;
import com.itgig.domain.entity.WalletTransaction;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.TransactionType;
import com.itgig.domain.enums.TxnDirection;
import com.itgig.dto.ProjectDtos.ProjectView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SPEC §9-②：SettlementServiceTest（抽成计算 / HALF_UP 精度 / 托管守恒 / 退款 / 仲裁分账）。
 * 说明：结算算法实现于 WalletService.settleOnAccept/refundEscrow/arbitrate/assertEscrowConservation
 * 与选标时的抽成快照（ProposalService.accept），不存在独立的 SettlementService 类，
 * 本用例即针对该真实实现验证。
 */
class SettlementServiceTest extends BaseIntegrationTest {

    private Wallet walletOf(String username) {
        return walletRepository.findByUserId(userId(username)).orElseThrow();
    }

    /** 该项目账本中某类型的金额合计 */
    private BigDecimal sumByType(Long projectId, TransactionType type) {
        return txnRepository.findByProjectId(projectId).stream()
                .filter(t -> t.getType() == type)
                .map(WalletTransaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** §5.2 守恒不变量：REFUND + SETTLE_INCOME + PLATFORM_FEE == ESCROW_FREEZE */
    private void assertConservation(Long projectId) {
        BigDecimal freeze = sumByType(projectId, TransactionType.ESCROW_FREEZE);
        BigDecimal allocated = sumByType(projectId, TransactionType.REFUND)
                .add(sumByType(projectId, TransactionType.SETTLE_INCOME))
                .add(sumByType(projectId, TransactionType.PLATFORM_FEE));
        assertEquals(0, freeze.compareTo(allocated),
                () -> "托管资金必须守恒：冻结 " + freeze + " != 已分配 " + allocated);
    }

    @Test
    @DisplayName("选标即快照抽成：feeRate=0.10，fee=1000.00，income=9000.00")
    void acceptSnapshotsFee() {
        ProjectView pv = fundedProject("10000");
        assertEquals(0, new BigDecimal("0.10").compareTo(pv.feeRate()), "抽成率 " + pv.feeRate());
        assertEquals(0, new BigDecimal("10000.00").compareTo(pv.escrowAmount()));
        assertEquals(0, new BigDecimal("1000.00").compareTo(pv.platformFee()));
        assertEquals(0, new BigDecimal("9000.00").compareTo(pv.developerIncome()));
        assertEquals(0, new BigDecimal("10000.00").compareTo(pv.agreedPrice()));
    }

    @Test
    @DisplayName("验收放款：四条账本 + 双方钱包正确 + 守恒断言通过")
    void settlementOnAcceptWritesBalancedLedger() {
        fundedProject("10000");
        Funding f = lastFunding();
        Long pid = f.projectId();
        deliverAndAccept(f);

        // 账本四条：冻结出、解冻出、开发者收入进、平台抽成出
        assertEquals(0, new BigDecimal("10000.00").compareTo(sumByType(pid, TransactionType.ESCROW_FREEZE)));
        assertEquals(0, new BigDecimal("10000.00").compareTo(sumByType(pid, TransactionType.ESCROW_RELEASE)));
        assertEquals(0, new BigDecimal("9000.00").compareTo(sumByType(pid, TransactionType.SETTLE_INCOME)));
        assertEquals(0, new BigDecimal("1000.00").compareTo(sumByType(pid, TransactionType.PLATFORM_FEE)));
        assertEquals(0, BigDecimal.ZERO.compareTo(sumByType(pid, TransactionType.REFUND)));
        assertConservation(pid);
        assertDoesNotThrow(() -> walletService.assertEscrowConservation(pid, new BigDecimal("10000")));

        // 客户：冻结清零；充值(10000+10000)-冻结10000 = 10000；
        // §11.4.2 充值即计支出：累计 = 充值 20000 + 托管冻结 10000 = 30000
        Wallet c = walletOf(f.client());
        assertEquals(0, BigDecimal.ZERO.compareTo(c.getFrozenAmount()));
        assertEquals(0, new BigDecimal("10000.00").compareTo(c.getBalance()));
        assertEquals(0, new BigDecimal("30000.00").compareTo(c.getTotalExpense()));
        // 开发者：入账 9000
        Wallet d = walletOf(f.developer());
        assertEquals(0, new BigDecimal("9000.00").compareTo(d.getBalance()));
        assertEquals(0, new BigDecimal("9000.00").compareTo(d.getTotalIncome()));

        // 完成的项目状态（require 为仓储级读取，不做当事人校验）
        assertEquals(ProjectStatus.COMPLETED, projectService.require(pid).getStatus());
    }

    @Test
    @DisplayName("HALF_UP 精度：100.05 抽成 10.01（非 10.00），收入 90.04")
    void halfUpRoundingEdge() {
        ProjectView pv = fundedProject("100.05");
        // 100.05 * 0.1000 = 10.005 → HALF_UP 保留 2 位 = 10.01；收入 = 90.04
        assertEquals(0, new BigDecimal("10.01").compareTo(pv.platformFee()),
                "平台抽成应为 10.01，实际 " + pv.platformFee());
        assertEquals(0, new BigDecimal("90.04").compareTo(pv.developerIncome()));

        Funding f = lastFunding();
        deliverAndAccept(f);
        Wallet d = walletOf(f.developer());
        assertEquals(0, new BigDecimal("90.04").compareTo(d.getBalance()));
        assertConservation(f.projectId());
    }

    @Test
    @DisplayName("HALF_UP 精度：3333.33 抽成 333.33（舍去 0.003），收入 3000.00")
    void halfUpRoundingTruncateSide() {
        ProjectView pv = fundedProject("3333.33");
        assertEquals(0, new BigDecimal("333.33").compareTo(pv.platformFee()));
        assertEquals(0, new BigDecimal("3000.00").compareTo(pv.developerIncome()));
    }

    @Test
    @DisplayName("取消退款：全额退回、冻结清零、累计支出回冲、守恒成立")
    void cancelAfterFundingRefundsInFull() {
        fundedProject("5000");
        Funding f = lastFunding();
        cancelProject(f, "需求变更，取消合作");

        Long pid = f.projectId();
        assertEquals(0, new BigDecimal("5000.00").compareTo(sumByType(pid, TransactionType.REFUND)));
        assertConservation(pid);
        assertDoesNotThrow(() -> walletService.assertEscrowConservation(pid, new BigDecimal("5000")));

        // §11.4.2 充值即计支出：recharge(15000)→totalExpense=15000, freeze(5000)→+5000=20000, refund(5000)→-5000=15000
        Wallet c = walletOf(f.client());
        assertEquals(0, new BigDecimal("15000.00").compareTo(c.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(c.getFrozenAmount()));
        assertEquals(0, new BigDecimal("15000.00").compareTo(c.getTotalExpense()));
    }

    @Test
    @DisplayName("仲裁分账：退 600 付 300 手续费 100，三方账本守恒")
    void arbitrateSplitConserves() {
        fundedProject("1000");
        Funding f = lastFunding();
        Long pid = f.projectId();
        walletService.arbitrate(userId(f.client()), userId(f.developer()),
                new BigDecimal("1000"), new BigDecimal("600"), new BigDecimal("300"), pid);

        assertEquals(0, new BigDecimal("600.00").compareTo(sumByType(pid, TransactionType.REFUND)));
        assertEquals(0, new BigDecimal("300.00").compareTo(sumByType(pid, TransactionType.SETTLE_INCOME)));
        assertEquals(0, new BigDecimal("100.00").compareTo(sumByType(pid, TransactionType.PLATFORM_FEE)));
        assertConservation(pid);

        // §11.4.2 充值即计支出：recharge(11000)+freeze(1000)-refund(600)=11400
        Wallet c = walletOf(f.client());
        assertEquals(0, new BigDecimal("10600.00").compareTo(c.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(c.getFrozenAmount()));
        assertEquals(0, new BigDecimal("11400.00").compareTo(c.getTotalExpense()));
        // 开发者：300
        Wallet d = walletOf(f.developer());
        assertEquals(0, new BigDecimal("300.00").compareTo(d.getBalance()));
        assertEquals(0, new BigDecimal("300.00").compareTo(d.getTotalIncome()));
    }

    @Test
    @DisplayName("仲裁超分 5003、负数 1002，且拒绝时钱包不被篡改")
    void arbitrateRejectsInvalidSplits() {
        fundedProject("1000");
        Funding f = lastFunding();
        Long pid = f.projectId();

        BusinessException over = assertThrows(BusinessException.class, () -> walletService.arbitrate(
                userId(f.client()), userId(f.developer()),
                new BigDecimal("1000"), new BigDecimal("700"), new BigDecimal("400"), pid));
        assertEquals(5003, over.getErrorCode().getCode());
        assertTrue(over.getMessage().contains("不得超过托管金额"), "实际: " + over.getMessage());

        assertThrows(BusinessException.class, () -> walletService.arbitrate(
                userId(f.client()), userId(f.developer()),
                new BigDecimal("1000"), new BigDecimal("-1"), new BigDecimal("500"), pid));

        // 两次非法仲裁均未触碰资金：冻结仍是 1000
        Wallet c = walletOf(f.client());
        assertEquals(0, new BigDecimal("1000.00").compareTo(c.getFrozenAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(sumByType(pid, TransactionType.REFUND)));
    }

    @Test
    @DisplayName("重复放款 5003：冻结不足时第二次 settleOnAccept 被拒")
    void doubleSettlementRejected() {
        fundedProject("1000");
        Funding f = lastFunding();
        Long pid = f.projectId();
        walletService.settleOnAccept(userId(f.client()), userId(f.developer()),
                new BigDecimal("1000"), new BigDecimal("900"), new BigDecimal("100"), pid);
        assertConservation(pid);

        BusinessException e = assertThrows(BusinessException.class, () -> walletService.settleOnAccept(
                userId(f.client()), userId(f.developer()),
                new BigDecimal("1000"), new BigDecimal("900"), new BigDecimal("100"), pid));
        assertEquals(5003, e.getErrorCode().getCode());
        assertTrue(e.getMessage().contains("客户托管冻结金额不足"), "实际: " + e.getMessage());
        // 二次调用被拒后账本仍守恒，开发者收入未翻倍
        assertConservation(pid);
        assertEquals(0, new BigDecimal("900.00").compareTo(sumByType(pid, TransactionType.SETTLE_INCOME)));
    }

    @Test
    @DisplayName("账本方向正确：冻结/解冻/抽成为 OUT，收入/退款为 IN")
    void ledgerDirections() {
        fundedProject("2000");
        Funding f = lastFunding();
        deliverAndAccept(f);
        List<WalletTransaction> txns = txnRepository.findByProjectId(f.projectId());
        for (WalletTransaction t : txns) {
            TxnDirection expected = switch (t.getType()) {
                case ESCROW_FREEZE, ESCROW_RELEASE, PLATFORM_FEE -> TxnDirection.OUT;
                case SETTLE_INCOME, REFUND -> TxnDirection.IN;
                default -> t.getDirection();
            };
            assertEquals(expected, t.getDirection(), t.getType() + " 方向应为 " + expected);
        }
        assertEquals(4, txns.size(), "该项目应恰有 4 条账本（冻结/解冻/收入/抽成）");
    }
}
