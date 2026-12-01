package com.itgig;

import com.itgig.common.BusinessException;
import com.itgig.domain.entity.RechargeOrder;
import com.itgig.dto.WalletDtos.TransactionView;
import com.itgig.dto.WalletDtos.WalletView;
import com.itgig.dto.WalletDtos.WithdrawRequest;
import com.itgig.dto.WalletDtos.WithdrawView;
import com.itgig.domain.enums.RechargeOrderStatus;
import com.itgig.domain.enums.Role;
import com.itgig.domain.enums.WithdrawMethod;
import com.itgig.service.PlatformSettingsService;
import com.itgig.service.RechargeOrderService;
import com.itgig.service.WalletService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SPEC §11.8-8：PointConversionTest。
 * 断言点：toCny/toPoints 的 HALF_UP 2 位精度；改汇率后旧订单（与旧提现单）金额不变（快照语义）；
 * 提现点数→元的折算与手续费口径一致（fee=round(points×费率,2)，actualCny=toCny(actualPoints, 快照汇率)）。
 * 测试库设置走 PlatformSettingsService 兜底值：exchangeRate=10、rechargeMin=100、withdrawMin=1000。
 */
class PointConversionTest extends BaseIntegrationTest {

    @Autowired
    protected RechargeOrderService rechargeOrderService;

    private static final BigDecimal TEN = new BigDecimal("10");

    private WalletView view(Long uid) {
        return walletService.view(uid);
    }

    private void assertCmp(String expected, BigDecimal actual, String what) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                what + " 期望 " + expected + "，实际 " + actual);
    }

    @Test
    @DisplayName("§11.4 静态换算：toCny/toPoints 一律 HALF_UP 保留 2 位（含 .005 进位与除不尽）")
    void halfUpPrecisionOfConversions() {
        // points / rate，HALF_UP 2 位
        assertEquals(new BigDecimal("123.46"),
                WalletService.toCny(new BigDecimal("1234.56"), TEN));   // 123.456 → 123.46
        assertEquals(new BigDecimal("0.01"),
                WalletService.toCny(new BigDecimal("0.05"), TEN));      // 0.005 → 0.01（HALF_UP 进位）
        assertEquals(new BigDecimal("0.00"),
                WalletService.toCny(new BigDecimal("0.04"), TEN));      // 0.004 → 0.00
        assertEquals(new BigDecimal("333.33"),
                WalletService.toCny(new BigDecimal("1000"), new BigDecimal("3"))); // 333.3333… → 333.33
        assertEquals(new BigDecimal("625.00"),
                WalletService.toCny(new BigDecimal("5000"), new BigDecimal("8")));
        // cny × rate，HALF_UP 2 位
        assertEquals(new BigDecimal("123.40"),
                WalletService.toPoints(new BigDecimal("12.34"), TEN));
        assertEquals(new BigDecimal("80.05"),
                WalletService.toPoints(new BigDecimal("8.0045"), TEN)); // 80.0450 → 80.05
        assertEquals(new BigDecimal("3.50"),
                WalletService.toPoints(new BigDecimal("0.5"), new BigDecimal("7")));
        // 退化输入按 0 处理，绝不抛算式异常
        assertEquals(new BigDecimal("0.00"), WalletService.toCny(new BigDecimal("100"), null));
        assertEquals(new BigDecimal("0.00"), WalletService.toCny(new BigDecimal("100"), BigDecimal.ZERO));
        assertEquals(new BigDecimal("0.00"), WalletService.toPoints(null, TEN));
    }

    @Test
    @DisplayName("§11.5 钱包视图/流水视图换算字段：unit=POINT、balanceCny/frozenCny/amountCny 按当前汇率")
    void walletAndTransactionViewsConvertAtCurrentRate() throws Exception {
        String u = username();
        Long uid = register(u, List.of(Role.CLIENT));
        walletService.recharge(uid, new BigDecimal("5000"), "TEST:RECHARGE");

        WalletView v = view(uid);
        assertCmp("5000.00", v.balance(), "balance");
        assertCmp("10.00", v.exchangeRate(), "exchangeRate");
        assertCmp("500.00", v.balanceCny(), "balanceCny");
        assertCmp("0.00", v.frozenCny(), "frozenCny");
        assertEquals("POINT", v.unit());
        assertEquals("资源点", v.unitLabel());

        List<TransactionView> txns = walletService.transactions(uid, null, 0, 20).content();
        assertCmp("5000.00", txns.get(0).amount(), "流水点数");
        assertCmp("500.00", txns.get(0).amountCny(), "流水 amountCny（rate=10）");

        settingsService.put(PlatformSettingsService.KEY_POINT_EXCHANGE_RATE, "8", "测试汇率");
        try {
            // amountCny 为展示换算值：跟随当前汇率 5000/8=625
            assertCmp("625.00", view(uid).balanceCny(), "balanceCny（rate=8）");
            assertCmp("625.00", walletService.transactions(uid, null, 0, 20)
                    .content().get(0).amountCny(), "amountCny（rate=8）");
        } finally {
            settingsService.put(PlatformSettingsService.KEY_POINT_EXCHANGE_RATE, "10", "恢复默认汇率");
        }

        // §11.5 公共换算接口
        MvcResult r = mockMvc.perform(get("/api/wallet/exchange-rate")
                        .header("Authorization", "Bearer " + loginToken(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.unitLabel").value("资源点"))
                .andExpect(jsonPath("$.data.cnySymbol").value("¥"))
                .andExpect(jsonPath("$.data.sandboxAutoConfirm").value(true))
                .andReturn();
        String json = r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertCmp("10.00", new BigDecimal(
                objectMapper.readTree(json).path("data").path("rate").asText()), "exchange-rate.rate");
        assertCmp("1000.00", new BigDecimal(
                objectMapper.readTree(json).path("data").path("redeemMin").asText()), "exchange-rate.redeemMin");
    }

    @Test
    @DisplayName("§11.3 汇率快照：改汇率后旧充值订单点数/amountCny 不变，新订单按新汇率")
    void rechargeOrderKeepsExchangeRateSnapshot() {
        String u = username();
        Long uid = register(u, List.of(Role.CLIENT));
        RechargeOrder old = rechargeOrderService.create(uid, new BigDecimal("1000"));
        assertCmp("10.00", old.getExchangeRate(), "旧订单汇率快照");
        assertCmp("100.00", old.getAmountCny(), "旧订单应付元");

        settingsService.put(PlatformSettingsService.KEY_POINT_EXCHANGE_RATE, "8", "测试汇率");
        try {
            RechargeOrder fresh = rechargeOrderService.create(uid, new BigDecimal("1000"));
            assertCmp("8.00", fresh.getExchangeRate(), "新订单汇率快照");
            assertCmp("125.00", fresh.getAmountCny(), "新订单应付元");

            RechargeOrder reloaded = rechargeOrderService.require(old.getId());
            assertEquals(RechargeOrderStatus.PENDING, reloaded.getStatus());
            assertCmp("100.00", reloaded.getAmountCny(), "旧订单 amountCny（汇率变更后）");
            assertCmp("10.00", reloaded.getExchangeRate(), "旧订单汇率（汇率变更后）");
            assertCmp("100.00",
                    com.itgig.service.RechargeOrderService.toView(reloaded).amountCny(),
                    "旧订单视图 amountCny");
        } finally {
            settingsService.put(PlatformSettingsService.KEY_POINT_EXCHANGE_RATE, "10", "恢复默认汇率");
        }
    }

    @Test
    @DisplayName("§11.4.5 提现折算：快照汇率/amountCny 落单锁定，fee 与 actualCny 口径一致且随汇率变更不漂移")
    void withdrawConversionMatchesFeeRateAndSnapshot() {
        String u = username();
        Long uid = register(u, List.of(Role.DEVELOPER));
        verifyRealname(uid);
        walletService.recharge(uid, new BigDecimal("20000"), "TEST:RECHARGE");

        WithdrawView vw = walletService.applyWithdrawView(uid, new WithdrawRequest(
                new BigDecimal("8000"), WithdrawMethod.ALIPAY, "alipay-convert@test.local", "折算测试"));
        assertCmp("8000.00", vw.points(), "提现点数");
        assertCmp("80.00", vw.feePoints(), "手续费点数（L1 费率 0.01）");
        assertCmp("7920.00", vw.actualPoints(), "实际到账点数");
        assertCmp("10.00", vw.exchangeRate(), "提现单汇率快照");
        assertCmp("800.00", vw.amountCny(), "amountCny = 8000/10");
        assertCmp("792.00", vw.actualCny(), "actualCny = 7920/10");

        // 资金动作按资源点全额冻结（与 v2.0 §5.6 一致）
        assertCmp("12000.00", walletOf(uid).getBalance(), "冻结后余额");
        assertCmp("8000.00", walletOf(uid).getFrozenAmount(), "冻结额");

        settingsService.put(PlatformSettingsService.KEY_POINT_EXCHANGE_RATE, "8", "测试汇率");
        try {
            WithdrawView history = walletService.withdrawals(uid).get(0);
            assertCmp("10.00", history.exchangeRate(), "历史提现单汇率（快照不漂移）");
            assertCmp("800.00", history.amountCny(), "历史提现单 amountCny（快照不漂移）");
            assertCmp("792.00", history.actualCny(), "历史提现单 actualCny（按快照汇率）");
            assertCmp("1500.00", view(uid).balanceCny(), "余额展示换算随当前汇率 12000/8");
        } finally {
            settingsService.put(PlatformSettingsService.KEY_POINT_EXCHANGE_RATE, "10", "恢复默认汇率");
        }

        // 门槛口径同样按资源点解释：低于 1000 点 → 5004
        BusinessException e = assertThrows(BusinessException.class,
                () -> walletService.applyWithdraw(uid, new WithdrawRequest(
                        new BigDecimal("999.99"), WithdrawMethod.ALIPAY,
                        "alipay-convert@test.local", "折算测试")));
        assertEquals(5004, e.getErrorCode().getCode());
    }

    private com.itgig.domain.entity.Wallet walletOf(Long uid) {
        return walletRepository.findByUserId(uid).orElseThrow();
    }
}
