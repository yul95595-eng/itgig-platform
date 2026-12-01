package com.itgig;

import com.fasterxml.jackson.databind.JsonNode;
import com.itgig.common.BusinessException;
import com.itgig.domain.entity.RechargeOrder;
import com.itgig.domain.entity.Wallet;
import com.itgig.domain.entity.WalletTransaction;
import com.itgig.domain.enums.RechargeOrderStatus;
import com.itgig.domain.enums.Role;
import com.itgig.domain.enums.TransactionStatus;
import com.itgig.domain.enums.TransactionType;
import com.itgig.domain.enums.TxnDirection;
import com.itgig.dto.WalletDtos.CreateRechargeOrderRequest;
import com.itgig.repository.RechargeOrderRepository;
import com.itgig.service.PlatformSettingsService;
import com.itgig.service.RechargeOrderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SPEC §11.8-7：RechargeOrderTest（AMENDMENT v2.1 充值订单状态机）。
 * 断言点：下单不产生账本（只落单）；沙箱确认到账且幂等（二次确认 409/5001）；
 * 关闭（CLOSED）后不可确认；sandbox.auto.confirm=false 时自助确认被拒 409/5008、
 * 但管理员审核仍可到账；越权确认/关闭被拒；驳回无资金动作。
 */
class RechargeOrderTest extends BaseIntegrationTest {

    @Autowired
    protected RechargeOrderService rechargeOrderService;
    @Autowired
    protected RechargeOrderRepository rechargeOrderRepository;

    private String bearer(String username) {
        return "Bearer " + loginToken(username);
    }

    private JsonNode dataOf(MvcResult r) throws Exception {
        return objectMapper.readTree(
                r.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    private Wallet walletOf(Long uid) {
        return walletRepository.findByUserId(uid).orElseThrow();
    }

    private List<WalletTransaction> txnsOf(Long uid) {
        return txnRepository.findAll().stream()
                .filter(t -> uid.equals(t.getUserId()))
                .sorted(Comparator.comparing(WalletTransaction::getId))
                .toList();
    }

    @Test
    @DisplayName("§11.4.1 下单只落单：不动钱包、不写账本；点数低于 100 资源点 400/5007")
    void creatingOrderTouchesNoMoney() throws Exception {
        String u = username();
        Long uid = register(u, List.of(Role.CLIENT));

        MvcResult r = mockMvc.perform(post("/api/wallet/recharge-orders")
                        .header("Authorization", bearer(u))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateRechargeOrderRequest(new BigDecimal("3000")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.statusLabel").value("待支付"))
                .andExpect(jsonPath("$.data.payChannel").value("WECHAT_QR"))
                .andReturn();
        JsonNode data = dataOf(r);
        assertEquals(0, new BigDecimal("3000.00").compareTo(new BigDecimal(data.path("points").asText())));
        assertEquals(0, new BigDecimal("10.00").compareTo(new BigDecimal(data.path("exchangeRate").asText())));
        assertEquals(0, new BigDecimal("300.00").compareTo(new BigDecimal(data.path("amountCny").asText())));
        assertTrue(data.path("orderNo").asText().startsWith("RC"), "订单号应以 RC 前缀生成");
        assertTrue(data.path("confirmedBy").isNull(), "PENDING 订单不得有确认人");
        assertTrue(data.path("paidAt").isNull(), "PENDING 订单不得有到账时间");

        // 核心诚实性：钱还没进来——钱包分文未动、账本零条
        Wallet w = walletOf(uid);
        assertEquals(0, BigDecimal.ZERO.compareTo(w.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(w.getFrozenAmount()));
        assertEquals(0L, txnRepository.countByUserId(uid), "创建订单绝不产生账本");

        // 低于 point.recharge.min=100（兜底）→ 5007
        BusinessException low = assertThrows(BusinessException.class,
                () -> rechargeOrderService.create(uid, new BigDecimal("99")));
        assertEquals(5007, low.getErrorCode().getCode());
        assertTrue(low.getMessage().contains("单笔充值不得低于 100.00 资源点"), "实际: " + low.getMessage());
        assertThrows(BusinessException.class,
                () -> rechargeOrderService.create(uid, new BigDecimal("-5")));
        assertEquals(0L, txnRepository.countByUserId(uid));
    }

    @Test
    @DisplayName("§11.4.2 沙箱确认到账：余额+账本恰一条 SANDBOX remark；二次确认 409/5001（幂等）")
    void sandboxConfirmPaysOutAndIsIdempotent() throws Exception {
        String u = username();
        Long uid = register(u, List.of(Role.CLIENT));
        RechargeOrder o = rechargeOrderService.create(uid, new BigDecimal("3000"));

        mockMvc.perform(post("/api/wallet/recharge-orders/{id}/confirm", o.getId())
                        .header("Authorization", bearer(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.statusLabel").value("已到账"))
                .andExpect(jsonPath("$.data.confirmedBy").value("USER_SANDBOX"));

        assertEquals(0, new BigDecimal("3000.00").compareTo(walletOf(uid).getBalance()));
        List<WalletTransaction> txns = txnsOf(uid);
        assertEquals(1, txns.size(), "确认到账应恰写一条 RECHARGE/IN 账本");
        WalletTransaction t = txns.get(0);
        assertEquals(TransactionType.RECHARGE, t.getType());
        assertEquals(TxnDirection.IN, t.getDirection());
        assertEquals(TransactionStatus.SUCCESS, t.getStatus());
        assertEquals("SANDBOX:WECHAT_QR:" + o.getOrderNo(), t.getRemark());

        RechargeOrder paid = rechargeOrderRepository.findById(o.getId()).orElseThrow();
        assertEquals(RechargeOrderStatus.PAID, paid.getStatus());
        assertNotNull(paid.getPaidAt());

        // 幂等：二次确认 409 / 5001，资金不再动
        mockMvc.perform(post("/api/wallet/recharge-orders/{id}/confirm", o.getId())
                        .header("Authorization", bearer(u)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(5001));
        assertEquals(0, new BigDecimal("3000.00").compareTo(walletOf(uid).getBalance()));
        assertEquals(1L, txnRepository.countByUserId(uid));
    }

    @Test
    @DisplayName("§11.4.4 本人关闭 PENDING → CLOSED；关闭后不可再确认/再关闭（5001）")
    void closedOrderCannotBeConfirmed() throws Exception {
        String u = username();
        Long uid = register(u, List.of(Role.CLIENT));
        RechargeOrder o = rechargeOrderService.create(uid, new BigDecimal("1000"));

        mockMvc.perform(post("/api/wallet/recharge-orders/{id}/cancel", o.getId())
                        .header("Authorization", bearer(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已关闭"));

        BusinessException confirm = assertThrows(BusinessException.class,
                () -> rechargeOrderService.confirmBySandbox(uid, o.getId()));
        assertEquals(5001, confirm.getErrorCode().getCode());
        BusinessException again = assertThrows(BusinessException.class,
                () -> rechargeOrderService.cancel(uid, o.getId()));
        assertEquals(5001, again.getErrorCode().getCode());
        assertEquals(0L, txnRepository.countByUserId(uid));
        assertEquals(0, BigDecimal.ZERO.compareTo(walletOf(uid).getBalance()));
    }

    @Test
    @DisplayName("§11.4.2 沙箱开关关闭：自助确认 409/5008；管理员 approve 仍可到账（ADMIN remark）")
    void sandboxDisabledRejectsSelfConfirmButAdminApproves() throws Exception {
        String u = username();
        Long uid = register(u, List.of(Role.CLIENT));
        settingsService.put(PlatformSettingsService.KEY_POINT_SANDBOX_AUTO_CONFIRM, "false", "测试：关闭沙箱");
        try {
            RechargeOrder o = rechargeOrderService.create(uid, new BigDecimal("3000"));
            BusinessException e = assertThrows(BusinessException.class,
                    () -> rechargeOrderService.confirmBySandbox(uid, o.getId()));
            assertEquals(5008, e.getErrorCode().getCode());

            mockMvc.perform(post("/api/wallet/recharge-orders/{id}/confirm", o.getId())
                            .header("Authorization", bearer(u)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(5008));
            assertEquals(0L, txnRepository.countByUserId(uid), "被拒的确认不得产生任何账本");

            // 管理员审核不受沙箱开关限制
            RechargeOrder approved = rechargeOrderService.approveByAdmin(o.getId());
            assertEquals(RechargeOrderStatus.PAID, approved.getStatus());
            assertEquals("ADMIN", approved.getConfirmedBy());
            assertEquals(0, new BigDecimal("3000.00").compareTo(walletOf(uid).getBalance()));
            List<WalletTransaction> txns = txnsOf(uid);
            assertEquals(1, txns.size());
            assertEquals("ADMIN:WECHAT_QR:" + o.getOrderNo(), txns.get(0).getRemark());
        } finally {
            settingsService.put(PlatformSettingsService.KEY_POINT_SANDBOX_AUTO_CONFIRM, "true", "恢复沙箱默认");
        }
        // 恢复后新订单可再次自助确认
        RechargeOrder o2 = rechargeOrderService.create(uid, new BigDecimal("500"));
        assertEquals(RechargeOrderStatus.PAID, rechargeOrderService.confirmBySandbox(uid, o2.getId()).getStatus());
    }

    @Test
    @DisplayName("§11.4 越权面：他人确认/关闭他人订单一律 5001，订单保持 PENDING 且零资金动作")
    void strangerCannotTouchOthersOrder() {
        String owner = username();
        Long ownerId = register(owner, List.of(Role.CLIENT));
        String stranger = username();
        Long strangerId = register(stranger, List.of(Role.CLIENT));
        RechargeOrder o = rechargeOrderService.create(ownerId, new BigDecimal("2000"));

        BusinessException c = assertThrows(BusinessException.class,
                () -> rechargeOrderService.confirmBySandbox(strangerId, o.getId()));
        assertEquals(5001, c.getErrorCode().getCode());
        assertTrue(c.getMessage().contains("只能确认本人"), "实际: " + c.getMessage());
        BusinessException x = assertThrows(BusinessException.class,
                () -> rechargeOrderService.cancel(strangerId, o.getId()));
        assertEquals(5001, x.getErrorCode().getCode());

        assertEquals(RechargeOrderStatus.PENDING,
                rechargeOrderRepository.findById(o.getId()).orElseThrow().getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(walletOf(ownerId).getBalance()));
        assertEquals(0L, txnRepository.countByUserId(ownerId));
    }

    @Test
    @DisplayName("§11.4.3 管理员驳回 → REJECTED 留痕 note，无资金动作；驳回后不可再确认/再驳回")
    void adminRejectKeepsWalletUntouched() {
        String u = username();
        Long uid = register(u, List.of(Role.CLIENT));
        RechargeOrder o = rechargeOrderService.create(uid, new BigDecimal("5000"));

        RechargeOrder rejected = rechargeOrderService.rejectByAdmin(o.getId(), "转账截图金额与订单不一致");
        assertEquals(RechargeOrderStatus.REJECTED, rejected.getStatus());
        assertEquals("转账截图金额与订单不一致", rejected.getNote());
        assertNull(rejected.getConfirmedBy());
        assertNull(rejected.getPaidAt());
        assertEquals(0L, txnRepository.countByUserId(uid));

        BusinessException e = assertThrows(BusinessException.class,
                () -> rechargeOrderService.confirmBySandbox(uid, o.getId()));
        assertEquals(5001, e.getErrorCode().getCode());
        assertTrue(e.getMessage().contains("已驳回"), "实际: " + e.getMessage());
        BusinessException e2 = assertThrows(BusinessException.class,
                () -> rechargeOrderService.rejectByAdmin(o.getId(), "再驳一次"));
        assertEquals(5001, e2.getErrorCode().getCode());
    }

    @Test
    @DisplayName("§11.5 GET /wallet/recharge-orders 本人分页只含自己的订单，倒序返回")
    void listRechargeOrdersIsSelfScoped() throws Exception {
        String u = username();
        Long uid = register(u, List.of(Role.CLIENT));
        rechargeOrderService.create(uid, new BigDecimal("1000"));
        rechargeOrderService.create(uid, new BigDecimal("2000"));
        String other = username();
        rechargeOrderService.create(register(other, List.of(Role.CLIENT)), new BigDecimal("1000"));

        MvcResult r = mockMvc.perform(get("/api/wallet/recharge-orders")
                        .header("Authorization", bearer(u)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode content = dataOf(r).path("content");
        assertEquals(2, content.size(), "只应看到本人两条订单");
        assertEquals(0, new BigDecimal("2000.00").compareTo(new BigDecimal(content.get(0).path("points").asText())),
                "默认按 id 倒序");
    }
}
