package com.itgig;

import com.itgig.domain.entity.Project;
import com.itgig.domain.entity.ProjectDeliverable;
import com.itgig.domain.enums.DeliverableStatus;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.TransactionType;
import com.itgig.dto.ProjectDtos.DeliverableRequest;
import com.itgig.dto.ProjectDtos.ProgressRequest;
import com.itgig.dto.ProjectDtos.ProjectView;
import com.itgig.dto.ProjectDtos.RevisionRequest;
import com.itgig.repository.ProjectDeliverableRepository;
import com.itgig.repository.ProjectRepository;
import com.itgig.service.PlatformSettingsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SPEC §9-⑤ / §5.2：托管超时自动验收（AMENDMENT v2.2 补齐的执行器链路）。
 * 定时任务在测试基座中被 app.escrow.scheduling-enabled=false 关闭，
 * 因此所有用例都显式调用 projectService.autoAcceptExpired()，模拟「调度触发的那一次扫描」。
 * 资金口径：默认 escrowDays=7、feeRate=0.10，成交价 10000 点 → 开发者 9000 点、平台 1000 点。
 */
class EscrowAutoAcceptTest extends BaseIntegrationTest {

    private static final String PRICE = "10000";

    @Autowired
    private ProjectRepository projectRepository;
    @Autowired
    private ProjectDeliverableRepository deliverableRepository;

    /** 推进到 DELIVERED（客户不验收，资金留在冻结态） */
    private Funding deliveredProject() {
        ProjectView funded = fundedProject(PRICE);
        Funding f = lastFunding();
        as(f.developer());
        try {
            projectService.updateProgress(f.projectId(), new ProgressRequest(80, "开发完成，进入自测"));
            projectService.submitDeliverable(f.projectId(), new DeliverableRequest(
                    "交付源码与部署文档", java.util.List.of("/api/uploads/deliver-v1.zip")));
        } finally {
            unbind();
        }
        assertEquals(ProjectStatus.DELIVERED,
                projectRepository.findById(f.projectId()).orElseThrow().getStatus());
        return f;
    }

    /** 把最近一轮交付时间回溯到 daysAgo 天前，制造「超时未验收」 */
    private void backdateDelivery(Long projectId, int daysAgo) {
        Project p = projectRepository.findById(projectId).orElseThrow();
        p.setDeliveredAt(LocalDateTime.now().minusDays(daysAgo));
        projectRepository.save(p);
    }

    /**
     * 测试隔离：整个 JVM 共用同一个内存库，且服务层的结算提交不会随用例回滚，
     * 因此其它用例（或本类上一个用例）遗留的「超时 DELIVERED 项目」会被本轮扫描捞走，
     * 导致返回计数不可预期。扫描本身是全表语义（生产上正是如此），
     * 所以先跑一次排空，再从干净状态开始断言精确计数。
     */
    private void drainStaleDeliveries() {
        projectService.autoAcceptExpired();
    }

    @Test
    @DisplayName("未超时的 DELIVERED 项目不被自动放款，资金保持冻结")
    void notExpiredIsSkipped() {
        drainStaleDeliveries();
        Funding f = deliveredProject();
        backdateDelivery(f.projectId(), 3);

        int handled = projectService.autoAcceptExpired();

        assertEquals(0, handled, "交付仅 3 天（阈值 7 天）不应被自动验收");
        Project p = projectRepository.findById(f.projectId()).orElseThrow();
        assertEquals(ProjectStatus.DELIVERED, p.getStatus());
        assertEquals(0, new BigDecimal(PRICE).compareTo(walletService.require(userId(f.client())).getFrozenAmount()),
                "未超时项目资金必须仍处于托管冻结");
        assertEquals(0, BigDecimal.ZERO.compareTo(walletService.require(userId(f.developer())).getBalance()),
                "开发者不应提前入账");
    }

    @Test
    @DisplayName("超时自动验收：放款结果与人工验收完全等价，并留下自动验收痕迹")
    void expiredProjectIsAutoAcceptedAndSettled() {
        drainStaleDeliveries();
        Funding f = deliveredProject();
        backdateDelivery(f.projectId(), 8);
        Long devId = userId(f.developer());
        Long clientId = userId(f.client());

        int handled = projectService.autoAcceptExpired();

        assertEquals(1, handled);
        Project p = projectRepository.findById(f.projectId()).orElseThrow();
        assertEquals(ProjectStatus.COMPLETED, p.getStatus());
        assertEquals(100, p.getProgress().intValue());
        assertNotNull(p.getCompletedAt());

        // 资金三方：客户解冻、开发者入账 9000、平台抽成 1000 记账
        assertEquals(0, BigDecimal.ZERO.compareTo(walletService.require(clientId).getFrozenAmount()));
        assertEquals(0, new BigDecimal("9000").compareTo(walletService.require(devId).getBalance()));
        long feeTxns = txnRepository.findByProjectId(p.getId()).stream()
                .filter(t -> t.getType() == TransactionType.PLATFORM_FEE).count();
        assertEquals(1, feeTxns, "自动验收必须产生平台抽成账本，与人工验收一致");
        assertEquals(0, new BigDecimal("1000").compareTo(
                txnRepository.findByProjectId(p.getId()).stream()
                        .filter(t -> t.getType() == TransactionType.PLATFORM_FEE)
                        .findFirst().orElseThrow().getAmount()));

        // 交付物留痕：状态归档为已验收，备注写明系统自动
        ProjectDeliverable d = deliverableRepository.findByProjectIdOrderByRoundDesc(p.getId()).get(0);
        assertEquals(DeliverableStatus.ACCEPTED, d.getStatus());
        assertTrue(d.getReviewNote().contains("自动验收"), "备注应说明是系统自动验收：" + d.getReviewNote());
    }

    @Test
    @DisplayName("每轮交付重置计时：修改后重新交付的，按最新一轮时间起算")
    void revisionRoundResetsTheClock() {
        drainStaleDeliveries();
        Funding f = deliveredProject();
        backdateDelivery(f.projectId(), 30);
        // 客户在超时前要求修改 → REVISION → 开发者二轮交付，deliveredAt 刷新为“现在”
        as(f.client());
        try {
            projectService.requestRevision(f.projectId(), new RevisionRequest("报表导出列宽需要调整"));
        } finally {
            unbind();
        }
        as(f.developer());
        try {
            projectService.submitDeliverable(f.projectId(), new DeliverableRequest(
                    "第二轮交付：已调整列宽", java.util.List.of("/api/uploads/deliver-v2.zip")));
        } finally {
            unbind();
        }

        int handled = projectService.autoAcceptExpired();

        assertEquals(0, handled, "二轮交付后计时重新开始，第一轮的历史时间不得触发放款");
        assertEquals(ProjectStatus.DELIVERED,
                projectRepository.findById(f.projectId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("REVISION / IN_PROGRESS 状态不在自动验收扫描范围内")
    void onlyDeliveredStatusIsScanned() {
        drainStaleDeliveries();
        ProjectView funded = fundedProject(PRICE);
        Funding f = lastFunding();
        as(f.developer());
        try {
            projectService.updateProgress(f.projectId(), new ProgressRequest(40, "需求梳理与架构设计完成"));
        } finally {
            unbind();
        }
        Project p = projectRepository.findById(f.projectId()).orElseThrow();
        p.setDeliveredAt(LocalDateTime.now().minusDays(30));
        projectRepository.save(p);

        assertEquals(0, projectService.autoAcceptExpired(), "IN_PROGRESS 项目绝不能被自动放款");
        assertEquals(ProjectStatus.IN_PROGRESS,
                projectRepository.findById(f.projectId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("escrow.auto.accept.days=0 关闭自动验收，保留人工验收流程")
    void zeroDaysDisablesAutoAccept() {
        drainStaleDeliveries();
        Funding f = deliveredProject();
        backdateDelivery(f.projectId(), 999);
        settingsService.put(PlatformSettingsService.KEY_ESCROW_AUTO_ACCEPT_DAYS, "0", "关闭自动验收");

        assertEquals(0, projectService.autoAcceptExpired());
        assertEquals(ProjectStatus.DELIVERED,
                projectRepository.findById(f.projectId()).orElseThrow().getStatus());
        assertEquals(0, new BigDecimal(PRICE).compareTo(walletService.require(userId(f.client())).getFrozenAmount()),
                "关闭后资金必须继续托管，不得放款");

        settingsService.put(PlatformSettingsService.KEY_ESCROW_AUTO_ACCEPT_DAYS, "7", "托管自动验收天数");
    }

    @Test
    @DisplayName("PUT /api/admin/settings 可修改自动验收天数并立即生效（差异 17 修复）")
    void adminCanUpdateEscrowAutoAcceptDays() throws Exception {
        String body = """
                {
                  "platformFeeRate": 0.10,
                  "autoReview": true,
                  "withdrawMinAmount": 1000,
                  "withdrawFeeRate": 0.01,
                  "escrowAutoAcceptDays": 3,
                  "exchangeRate": 10,
                  "rechargeMin": 100,
                  "rechargeOptions": "100,500",
                  "wechatQrUrl": "/api/uploads/wechat-qr-demo.png",
                  "sandboxAutoConfirm": true
                }
                """;

        mockMvc.perform(put("/api/admin/settings")
                        .header("Authorization", "Bearer " + loginToken(ADMIN_USERNAME))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.escrowAutoAcceptDays").value(3));

        // 写库后读取视图与服务层取值必须一致（证明「可写」不是空响应）
        assertEquals(3, settingsService.escrowAutoAcceptDays());

        String invalid = body.replace("\"escrowAutoAcceptDays\": 3", "\"escrowAutoAcceptDays\": -1");
        mockMvc.perform(put("/api/admin/settings")
                        .header("Authorization", "Bearer " + loginToken(ADMIN_USERNAME))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001));
    }
}
