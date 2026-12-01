package com.itgig;

import com.itgig.common.BusinessException;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.ReviewDirection;
import com.itgig.domain.enums.Role;
import com.itgig.dto.ProjectDtos.ReviewRequest;
import com.itgig.dto.ProjectDtos.ReviewView;
import com.itgig.dto.ProjectDtos.ProjectView;
import com.itgig.dto.ProposalDtos.ProposalView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SPEC §9-⑥：ReviewOneShotTest（重复评价 5005）。
 * 覆盖 §6.6 评价规则：
 * 1) 仅项目双方可互评（管理员也不豁免——评价是交易行为）；
 * 2) 仅 COMPLETED 项目可评价 → 5001；
 * 3) 同项目同方向一次性 → 5005/409；两个方向彼此独立，允许互评；
 * 4) 写入后重算被评人聚合均分（§4.1 devRating 与 clientRating 两组字段），
 *    并触发成长值（§5.3：收 5 星 +50，4 星 +20）。
 */
class ReviewOneShotTest extends BaseIntegrationTest {

    private ReviewRequest rreq(int score) {
        return new ReviewRequest(score, score, score, score, List.of("交付准时", "沟通顺畅"),
                "合作非常愉快，验收顺利，期待下次再合作。");
    }

    private String bearer(String username) {
        return "Bearer " + loginToken(username);
    }

    private User userOf(Long id) {
        return userRepository.findById(id).orElseThrow();
    }

    /** 造一个 COMPLETED 项目（含托管与结算），返回交易双方上下文 */
    private Funding completedProject(String price) {
        ProjectView funded = fundedProject(price);
        Funding f = lastFunding();
        deliverAndAccept(f);
        return f;
    }

    /** 指定双方的完整成交链路（用于双身份用户跨角色场景） */
    private Funding deal(String clientName, String devName, String price) {
        Long rid = publish(clientName, "互评隔离需求-" + clientName + "-" + price, price);
        ProposalView p = bid(rid, devName, price);
        ProjectView project = accept(p.id(), clientName);
        fund(clientName, project.id(), price);
        Funding f = new Funding(clientName, devName, rid, p.id(), project.id());
        deliverAndAccept(f);
        return f;
    }

    @Test
    @DisplayName("完成后客户评价开发者：方向自动派生、均分重算、成长值+50、可被查询")
    void reviewAfterCompletionSetsDirectionAndAggregate() throws Exception {
        Funding f = completedProject("2000");
        Long devId = userId(f.developer());
        int growthBefore = growthService.growthValueOf(devId);

        ReviewView v = reviewService.review(f.projectId(), rreq(5), principal(f.client()));
        assertEquals(ReviewDirection.CLIENT_TO_DEVELOPER, v.direction());
        assertEquals(f.projectId(), v.projectId());
        assertEquals(5, v.score());

        User dev = userOf(devId);
        assertEquals(1, dev.getDevRatingCount());
        assertEquals(0, new BigDecimal("5.00").compareTo(dev.getDevRatingAvg()));
        // §5.3 收 5 星评价 +50
        assertEquals(growthBefore + 50, growthService.growthValueOf(devId));

        // 被评人视角查询（GET /api/users/{id}/reviews）
        mockMvc.perform(get("/api/users/" + devId + "/reviews")
                        .header(HttpHeaders.AUTHORIZATION, bearer(f.developer())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].direction").value("CLIENT_TO_DEVELOPER"));
    }

    @Test
    @DisplayName("同方向重复评价被拒 5005/409（服务层与 HTTP 双链路）")
    void duplicateSameDirectionRejected5005() throws Exception {
        Funding f = completedProject("1500");
        reviewService.review(f.projectId(), rreq(5), principal(f.client()));

        BusinessException e = assertThrows(BusinessException.class,
                () -> reviewService.review(f.projectId(), rreq(4), principal(f.client())));
        assertEquals(5005, e.getErrorCode().getCode());
        assertEquals("该项目的该方向评价已存在", e.getMessage());
        assertEquals(409, e.getErrorCode().getHttpStatus());

        // HTTP 双发：第一个 200，第二个 409 + 5005（换一个全新项目，避免与上面服务层写入相互干扰）
        Funding g = completedProject("1600");
        String body = objectMapper.writeValueAsString(rreq(5));
        mockMvc.perform(post("/api/projects/" + g.projectId() + "/reviews")
                        .header(HttpHeaders.AUTHORIZATION, bearer(g.client()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.direction").value("CLIENT_TO_DEVELOPER"));
        mockMvc.perform(post("/api/projects/" + g.projectId() + "/reviews")
                        .header(HttpHeaders.AUTHORIZATION, bearer(g.client()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(5005));
    }

    @Test
    @DisplayName("双向互评互不冲突：开发者回评客户走 DEVELOPER_TO_CLIENT 并计入客户均分")
    void bothDirectionsAllowedAndIndependent() {
        Funding f = completedProject("1800");
        Long clientId = userId(f.client());
        int clientGrowthBefore = growthService.growthValueOf(clientId);

        reviewService.review(f.projectId(), rreq(5), principal(f.client()));
        ReviewView back = reviewService.review(f.projectId(), rreq(4), principal(f.developer()));
        assertEquals(ReviewDirection.DEVELOPER_TO_CLIENT, back.direction());

        User client = userOf(clientId);
        assertEquals(1, client.getClientRatingCount());
        assertEquals(0, new BigDecimal("4.00").compareTo(client.getClientRatingAvg()));
        // 4 星评价 +20（§5.3）
        assertEquals(clientGrowthBefore + 20, growthService.growthValueOf(clientId));
        // 两个方向互不串账：客户方向只进 clientRating*，开发者方向只进 devRating*
        assertEquals(0, client.getDevRatingCount());
        assertEquals(1, userOf(userId(f.developer())).getDevRatingCount());
    }

    @Test
    @DisplayName("第三方与管理员均不可代为评价 → 2002（评价是交易行为）")
    void strangerAndAdminCannotReview() {
        Funding f = completedProject("1200");
        String stranger = username();
        register(stranger, List.of(Role.CLIENT));

        BusinessException e1 = assertThrows(BusinessException.class,
                () -> reviewService.review(f.projectId(), rreq(5), principal(stranger)));
        assertEquals(2002, e1.getErrorCode().getCode());
        assertEquals("只有项目双方可以互相评价", e1.getMessage());

        // 管理员同样被拒：精确到交易双方的身份匹配，无 ADMIN 豁免
        BusinessException e2 = assertThrows(BusinessException.class,
                () -> reviewService.review(f.projectId(), rreq(5), principal(ADMIN_USERNAME)));
        assertEquals(2002, e2.getErrorCode().getCode());
    }

    @Test
    @DisplayName("未完成项目不可评价 → 5001/409（先于一次性约束校验）")
    void cannotReviewUnfinishedProject() throws Exception {
        ProjectView funded = fundedProject("2500"); // IN_PROGRESS
        Funding f = lastFunding();

        BusinessException e = assertThrows(BusinessException.class,
                () -> reviewService.review(f.projectId(), rreq(5), principal(f.client())));
        assertEquals(5001, e.getErrorCode().getCode());
        assertEquals("项目完成后才能评价", e.getMessage());

        mockMvc.perform(post("/api/projects/" + funded.id() + "/reviews")
                        .header(HttpHeaders.AUTHORIZATION, bearer(f.client()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rreq(5))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(5001));
    }

    @Test
    @DisplayName("双身份用户：开发者均分与客户均分按方向隔离，互不污染")
    void dualRoleUserRatingsAreIsolatedByDirection() {
        String dual = username();
        Long dualId = register(dual, List.of(Role.CLIENT, Role.DEVELOPER));
        verifyRealname(dualId);
        String otherClient = username();
        String otherDev = username();
        register(otherClient, List.of(Role.CLIENT));
        verifyRealname(register(otherDev, List.of(Role.DEVELOPER)));

        // 场景一：dual 以开发者身份接单，收到 5 星（CLIENT_TO_DEVELOPER）
        Funding a = deal(otherClient, dual, "1000");
        reviewService.review(a.projectId(), rreq(5), principal(otherClient));

        // 场景二：dual 以客户身份发包，收到 2 星（DEVELOPER_TO_CLIENT）
        Funding b = deal(dual, otherDev, "1100");
        reviewService.review(b.projectId(), rreq(2), principal(otherDev));

        User u = userOf(dualId);
        // 修复前：两处均分都会变成 (5+2)/2 = 3.50、条数都是 2（互相污染）
        assertEquals(1, u.getDevRatingCount());
        assertEquals(0, new BigDecimal("5.00").compareTo(u.getDevRatingAvg()));
        assertEquals(1, u.getClientRatingCount());
        assertEquals(0, new BigDecimal("2.00").compareTo(u.getClientRatingAvg()));
    }
}
