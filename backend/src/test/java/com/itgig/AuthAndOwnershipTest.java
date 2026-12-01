package com.itgig;

import com.fasterxml.jackson.databind.JsonNode;
import com.itgig.common.BusinessException;
import com.itgig.domain.enums.ConversationType;
import com.itgig.domain.enums.RequirementCategory;
import com.itgig.domain.enums.Role;
import com.itgig.dto.ChatDtos.OpenConversationRequest;
import com.itgig.dto.ChatDtos.SendMessageRequest;
import com.itgig.dto.RequirementDtos.UpdateRequirementRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SPEC §9-④：AuthAndOwnershipTest（未带 token → 401；A 不能越权操作/读取 B 的资源 → 403）。
 * 说明：钱包/会话列表等端点一律以 token 身份为唯一数据边界（不存在按 userId 读他人钱包的
 * REST 面），故"读 B 钱包"在 HTTP 层的验证方式是：A 持 token 只能拿到 A 自己的钱包。
 */
class AuthAndOwnershipTest extends BaseIntegrationTest {

    private String bearer(String username) {
        return "Bearer " + loginToken(username);
    }

    private JsonNode dataOf(MvcResult r) throws Exception {
        return objectMapper.readTree(
                r.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    @Test
    @DisplayName("匿名访问受限资源：401 + code 2001（钱包/会话/后台一律拒绝）")
    void anonymousRequestsRejected401() throws Exception {
        mockMvc.perform(get("/api/wallet"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(2001));
        mockMvc.perform(get("/api/conversations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(2001));
        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    @DisplayName("伪造 token：验签失败视同未登录 → 401，而不是 500")
    void bogusTokenRejected401() throws Exception {
        mockMvc.perform(get("/api/wallet").header("Authorization", "Bearer not.a.valid.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(2001));
    }

    @Test
    @DisplayName("A 不能用 PUT 修改 B 的需求：403 + code 2002")
    void strangerCannotUpdateOthersRequirement() throws Exception {
        String owner = username();
        register(owner, List.of(Role.CLIENT));
        Long rid = publish(owner, "他人需求-" + owner, "1000");

        String stranger = username();
        register(stranger, List.of(Role.CLIENT));
        UpdateRequirementRequest body = new UpdateRequirementRequest(
                "越权改标题", "越权改描述", RequirementCategory.WEB, List.of("Java"),
                new BigDecimal("100"), new BigDecimal("2000"), 14, LocalDate.now().plusDays(30));
        mockMvc.perform(put("/api/requirements/{id}", rid)
                        .header("Authorization", bearer(stranger))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2002));
    }

    @Test
    @DisplayName("A 读不到 B 的项目详情：403；交易双方本人可读：200")
    void strangerCannotReadOthersProject() throws Exception {
        fundedProject("1000");
        Funding f = lastFunding();

        String stranger = username();
        register(stranger, List.of(Role.CLIENT));
        mockMvc.perform(get("/api/projects/{id}", f.projectId())
                        .header("Authorization", bearer(stranger)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2002));

        mockMvc.perform(get("/api/projects/{id}", f.projectId())
                        .header("Authorization", bearer(f.client())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(f.projectId()));
    }

    @Test
    @DisplayName("钱包视图只暴露 token 本人数据：A 的 GET /api/wallet 只有 A 的余额")
    void walletEndpointIsSelfScoped() throws Exception {
        String a = username();
        Long aId = register(a, List.of(Role.CLIENT));
        walletService.recharge(aId, new BigDecimal("777"), "TEST:RECHARGE");

        MvcResult r = mockMvc.perform(get("/api/wallet")
                        .header("Authorization", bearer(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode data = dataOf(r);
        assertEquals(0, new BigDecimal("777.00").compareTo(new BigDecimal(data.path("balance").asText())),
                "钱包余额应为 A 自己的 777.00，实际: " + data.path("balance").asText());
        assertTrue(data.has("frozenAmount"), "响应字段应与 SPEC §6.7 WalletView 对齐");
        // 结构上不存在 /api/wallet/{userId} 之类的越权读取面（身份只来自 SecurityPrincipal）
    }

    @Test
    @DisplayName("会话越权：非参与者读消息，服务层 2002、HTTP 403；参与者本人 200")
    void strangerCannotReadConversation() throws Exception {
        fundedProject("1000");
        Funding f = lastFunding();

        var cv = chatService.open(new OpenConversationRequest(
                ConversationType.PROJECT, f.projectId(), null), principal(f.client()));
        chatService.send(cv.id(), new SendMessageRequest("关于排期的第一条消息", null),
                principal(f.developer()));

        String stranger = username();
        register(stranger, List.of(Role.CLIENT));

        BusinessException e = assertThrows(BusinessException.class,
                () -> chatService.messages(cv.id(), null, 20, principal(stranger)));
        assertEquals(2002, e.getErrorCode().getCode());
        assertTrue(e.getMessage().contains("非会话参与者"), "实际: " + e.getMessage());

        mockMvc.perform(get("/api/conversations/{id}/messages", cv.id())
                        .header("Authorization", bearer(stranger)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2002));

        mockMvc.perform(get("/api/conversations/{id}/messages", cv.id())
                        .header("Authorization", bearer(f.developer())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    @DisplayName("普通客户进入后台区：hasRole(ADMIN) 拦截 → 403 + code 2002；管理员 200")
    void clientCannotEnterAdminArea() throws Exception {
        String client = username();
        register(client, List.of(Role.CLIENT));
        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", bearer(client)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2002));

        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", bearer(ADMIN_USERNAME)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }
}
