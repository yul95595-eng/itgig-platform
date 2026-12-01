package com.itgig;

import com.itgig.common.PageResult;
import com.itgig.dto.WalletDtos.TransactionView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 回归测试：管理员审计全平台流水（userId == null）。
 * 旧实现在只读查询里调用 getOrCreate(null)，试图创建 user_id 为 NULL 的钱包，
 * 撞数据库非空约束抛 500；本测试锁死"只读查询不产生副作用"这一语义。
 */
class AdminTransactionsTest extends BaseIntegrationTest {

    @Test
    @DisplayName("管理员不传 userId 查全平台流水：不报错，且能看到真实流水")
    void queryAllWithoutUserId() {
        fundedProject("5000");

        PageResult<TransactionView> all = assertDoesNotThrow(
                () -> walletService.transactions(null, null, 0, 50));

        assertTrue(all.totalElements() > 0, "全平台流水应非空");
        assertFalse(all.content().isEmpty());
    }

    @Test
    @DisplayName("传 userId 只查该用户流水，且是全平台流水库的子集")
    void queryByUserId() {
        fundedProject("5000");
        Long clientId = userId(lastFunding().client());

        PageResult<TransactionView> mine = walletService.transactions(clientId, null, 0, 50);
        PageResult<TransactionView> all = walletService.transactions(null, null, 0, 1000);

        assertTrue(mine.totalElements() > 0, "客户应有充值与托管流水");
        assertTrue(mine.totalElements() <= all.totalElements());
        assertTrue(mine.content().stream()
                        .allMatch(t -> all.content().stream().anyMatch(a -> a.id().equals(t.id()))),
                "单用户流水应是全平台流水的子集");
    }

    @Test
    @DisplayName("查不存在用户的流水：返回空集，不新建钱包")
    void queryUnknownUser() {
        long before = walletRepository.count();

        PageResult<TransactionView> r = assertDoesNotThrow(
                () -> walletService.transactions(999999999L, null, 0, 10));

        assertEquals(0, r.totalElements());
        assertEquals(before, walletRepository.count(), "只读查询不应新建钱包");
    }
}
