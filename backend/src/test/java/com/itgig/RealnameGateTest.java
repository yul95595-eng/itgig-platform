package com.itgig;

import com.itgig.common.BusinessException;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.ProposalStatus;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.Role;
import com.itgig.dto.ProposalDtos.CreateProposalRequest;
import com.itgig.dto.ProposalDtos.ProposalView;
import com.itgig.dto.UserDtos.RealnameRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SPEC §9-⑤：RealnameGateTest（未实名投标 → 403/2003）。
 * 覆盖 §5.5 投标门槛链（这是旧项目完全缺失的防线）：
 * 1) 角色门槛：非 DEVELOPER 投标 → 2002；
 * 2) 实名门槛：realnameStatus != VERIFIED（含 UNVERIFIED 与审核中 PENDING）→ 2003；
 * 3) 账号状态门槛：非 ACTIVE → 服务层 2004；登录入口同样拒绝非 ACTIVE；
 * 4) 自投禁令：作者投自己的需求 → 4007。
 * 说明：HTTP 侧冻结账号会先被 JwtAuthFilter 拦在认证层（filter 只为 ACTIVE 账号注入身份），
 * 表现为 401/2001；2004 属服务层语义，用 SecurityContext 直调断言（与 SPEC §9 意图一致）。
 */
class RealnameGateTest extends BaseIntegrationTest {

    private CreateProposalRequest cpr(String price) {
        return new CreateProposalRequest(new BigDecimal(price), 10, "同类项目经验丰富，可按期交付。", null);
    }

    private String bearer(String username) {
        return "Bearer " + loginToken(username);
    }

    @Test
    @DisplayName("未实名开发者投标被拒 2003（服务层与 HTTP 双链路），实名通过后放行")
    void unverifiedDeveloperCannotBid() throws Exception {
        String c = username();
        String d = username();
        register(c, List.of(Role.CLIENT));
        Long devId = register(d, List.of(Role.DEVELOPER));
        // 注册默认 UNVERIFIED（见 AuthService.register）
        Long rid = publish(c, "实名门槛测试需求", "3000");

        as(d);
        BusinessException e = assertThrows(BusinessException.class, () -> proposalService.bid(rid, cpr("2800")));
        unbind();
        assertEquals(2003, e.getErrorCode().getCode());
        assertEquals("请先完成实名认证后再投标", e.getMessage());
        assertEquals(403, e.getErrorCode().getHttpStatus());

        // HTTP：POST /api/requirements/{id}/proposals 未实名 → 403 + code 2003
        mockMvc.perform(post("/api/requirements/" + rid + "/proposals")
                        .header(HttpHeaders.AUTHORIZATION, bearer(d))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cpr("2800"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2003))
                .andExpect(jsonPath("$.message").value("请先完成实名认证后再投标"));

        // 走 §6.10 实名两步审核后，投标应成功
        verifyRealname(devId);
        ProposalView v = bid(rid, d, "2800");
        assertEquals(ProposalStatus.SUBMITTED, v.status());
        assertEquals(0, new BigDecimal("2800").compareTo(v.price()));
    }

    @Test
    @DisplayName("实名审核中（PENDING）同样被拒 2003，只有 VERIFIED 可投标")
    void pendingRealnameStillBlocked() {
        String c = username();
        String d = username();
        register(c, List.of(Role.CLIENT));
        Long devId = register(d, List.of(Role.DEVELOPER));
        Long rid = publish(c, "PENDING实名拦截需求", "1800");

        userService.submitRealname(devId, new RealnameRequest("测试实名", "110101199001011234"));
        assertEquals(RealnameStatus.PENDING,
                userRepository.findById(devId).orElseThrow().getRealnameStatus());

        as(d);
        BusinessException e = assertThrows(BusinessException.class, () -> proposalService.bid(rid, cpr("1700")));
        unbind();
        assertEquals(2003, e.getErrorCode().getCode());
    }

    @Test
    @DisplayName("已实名但账号冻结：服务层投标 2004；登录入口按状态给出 2004 语义消息")
    void frozenAccountCannotBidOrLogin() {
        String c = username();
        String d = username();
        register(c, List.of(Role.CLIENT));
        Long devId = register(d, List.of(Role.DEVELOPER));
        verifyRealname(devId);
        Long rid = publish(c, "冻结账号拦截需求", "2400");

        userService.setAccountStatus(devId, AccountStatus.FROZEN);

        // 服务层门槛（身份已注入时）：非 ACTIVE → 2004
        as(d);
        BusinessException e = assertThrows(BusinessException.class, () -> proposalService.bid(rid, cpr("2300")));
        unbind();
        assertEquals(2004, e.getErrorCode().getCode());
        assertEquals("账号状态异常，禁止操作", e.getMessage());

        // 登录入口：非 ACTIVE 一律拒绝（冻结/封禁消息区分）
        BusinessException le = assertThrows(BusinessException.class, () -> loginToken(d));
        assertEquals(2004, le.getErrorCode().getCode());
        assertTrue(le.getMessage().contains("冻结"), "实际: " + le.getMessage());

        userService.setAccountStatus(devId, AccountStatus.BANNED);
        BusinessException be = assertThrows(BusinessException.class, () -> loginToken(d));
        assertTrue(be.getMessage().contains("封禁"), "实际: " + be.getMessage());
    }

    @Test
    @DisplayName("纯客户角色投标 → 角色门槛 2002（先于实名门槛触发）")
    void clientRoleCannotBid() throws Exception {
        String c = username();
        register(c, List.of(Role.CLIENT));
        Long rid = publish(c, "客户角色不可投标需求", "2000");

        as(c);
        BusinessException e = assertThrows(BusinessException.class, () -> proposalService.bid(rid, cpr("1900")));
        unbind();
        assertEquals(2002, e.getErrorCode().getCode());

        mockMvc.perform(post("/api/requirements/" + rid + "/proposals")
                        .header(HttpHeaders.AUTHORIZATION, bearer(c))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cpr("1900"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2002));
    }

    @Test
    @DisplayName("双身份作者投自己的需求 → 4007（实名门槛之后仍被自投禁令拦截）")
    void selfBidForbidden() throws Exception {
        String both = username();
        Long id = register(both, List.of(Role.CLIENT, Role.DEVELOPER));
        verifyRealname(id);
        Long rid = publish(both, "自投禁令测试需求", "1500");

        as(both);
        BusinessException e = assertThrows(BusinessException.class, () -> proposalService.bid(rid, cpr("1400")));
        unbind();
        assertEquals(4007, e.getErrorCode().getCode());
        assertEquals("不能投标自己发布的需求", e.getMessage());

        mockMvc.perform(post("/api/requirements/" + rid + "/proposals")
                        .header(HttpHeaders.AUTHORIZATION, bearer(both))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cpr("1400"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(4007));
    }

    @Test
    @DisplayName("一人一标：重复投标为幂等覆盖更新，绝不新增第二条 SUBMITTED")
    void duplicateBidIsIdempotentUpdate() {
        String c = username();
        String d = username();
        register(c, List.of(Role.CLIENT));
        Long devId = register(d, List.of(Role.DEVELOPER));
        verifyRealname(devId);
        Long rid = publish(c, "一人一标测试需求", "3600");

        ProposalView first = bid(rid, d, "3500");
        ProposalView second = bid(rid, d, "3200");
        assertEquals(first.id(), second.id(), "同一人同一需求应复用同一条投标记录");
        assertEquals(0, new BigDecimal("3200").compareTo(second.price()), "重复投标按覆盖更新语义生效");
    }
}
