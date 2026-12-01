package com.itgig;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.RequirementStatus;
import com.itgig.dto.ProjectDtos.AcceptRequest;
import com.itgig.dto.ProjectDtos.CancelProjectRequest;
import com.itgig.dto.ProjectDtos.DeliverableRequest;
import com.itgig.dto.ProjectDtos.ProgressRequest;
import com.itgig.dto.ProjectDtos.ProjectView;
import com.itgig.dto.ProjectDtos.RevisionRequest;
import com.itgig.service.ProjectService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SPEC §9-①：ProjectStateMachineTest
 * 所有合法流转必须通过；非法流转一律 5001（HTTP 409）。
 */
class ProjectStateMachineTest extends BaseIntegrationTest {

    @Autowired
    private ObjectMapper mapper;

    /** SPEC §5.1 项目状态机：与枚举内置矩阵逐对核对（7×7 全量断言） */
    private static final Map<ProjectStatus, Set<ProjectStatus>> EXPECTED = Map.of(
            ProjectStatus.PENDING_FUNDING, EnumSet.of(ProjectStatus.IN_PROGRESS, ProjectStatus.CANCELLED),
            ProjectStatus.IN_PROGRESS, EnumSet.of(ProjectStatus.DELIVERED, ProjectStatus.DISPUTED, ProjectStatus.CANCELLED),
            ProjectStatus.DELIVERED, EnumSet.of(ProjectStatus.REVISION, ProjectStatus.COMPLETED, ProjectStatus.DISPUTED),
            ProjectStatus.REVISION, EnumSet.of(ProjectStatus.DELIVERED, ProjectStatus.DISPUTED, ProjectStatus.CANCELLED),
            ProjectStatus.DISPUTED, EnumSet.of(ProjectStatus.COMPLETED, ProjectStatus.CANCELLED),
            ProjectStatus.COMPLETED, EnumSet.noneOf(ProjectStatus.class),
            ProjectStatus.CANCELLED, EnumSet.noneOf(ProjectStatus.class));

    @Test
    @DisplayName("项目状态机矩阵：全部 49 组流转与 SPEC 完全一致")
    void projectTransitionMatrix() {
        for (ProjectStatus from : ProjectStatus.values()) {
            for (ProjectStatus to : ProjectStatus.values()) {
                boolean expected = EXPECTED.get(from).contains(to);
                assertEquals(expected, from.canTransitTo(to),
                        () -> "流转 " + from + " -> " + to + " 判定错误");
            }
        }
    }

    @Test
    @DisplayName("任何状态不可自环；终态不可再流转；守卫抛 5001/409")
    void selfAndTerminalTransitionsRejected() {
        for (ProjectStatus s : ProjectStatus.values()) {
            assertFalse(s.canTransitTo(s), s + " 不应允许自环流转");
        }
        for (ProjectStatus terminal : List.of(ProjectStatus.COMPLETED, ProjectStatus.CANCELLED)) {
            for (ProjectStatus to : ProjectStatus.values()) {
                assertFalse(terminal.canTransitTo(to), "终态 " + terminal + " 不应可流转到 " + to);
            }
        }
        // 守卫方法：非法流转 → INVALID_STATE_TRANSITION(5001)，HTTP 409
        BusinessException be = assertThrows(BusinessException.class,
                () -> ProjectService.assertTransit(ProjectStatus.COMPLETED, ProjectStatus.IN_PROGRESS));
        assertEquals(ErrorCode.INVALID_STATE_TRANSITION, be.getErrorCode());
        assertEquals(5001, be.getErrorCode().getCode());
        assertEquals(409, be.getErrorCode().getHttpStatus());
        org.junit.jupiter.api.Assertions.assertTrue(be.getMessage().contains("项目状态不允许从"),
                "错误信息应说明非法流转，实际: " + be.getMessage());
        // 合法流转不抛
        ProjectService.assertTransit(ProjectStatus.PENDING_FUNDING, ProjectStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("需求状态机矩阵与 SPEC §5.1 一致")
    void requirementTransitionMatrix() {
        Map<RequirementStatus, Set<RequirementStatus>> expected = Map.of(
                RequirementStatus.PENDING_REVIEW, EnumSet.of(RequirementStatus.OPEN, RequirementStatus.REJECTED),
                RequirementStatus.OPEN, EnumSet.of(RequirementStatus.ASSIGNED, RequirementStatus.CANCELLED),
                RequirementStatus.ASSIGNED, EnumSet.of(RequirementStatus.COMPLETED, RequirementStatus.CANCELLED),
                RequirementStatus.COMPLETED, EnumSet.noneOf(RequirementStatus.class),
                RequirementStatus.CANCELLED, EnumSet.noneOf(RequirementStatus.class),
                RequirementStatus.REJECTED, EnumSet.noneOf(RequirementStatus.class));
        for (RequirementStatus from : RequirementStatus.values()) {
            for (RequirementStatus to : RequirementStatus.values()) {
                assertEquals(expected.get(from).contains(to), from.canTransitTo(to),
                        () -> "需求流转 " + from + " -> " + to + " 判定错误");
            }
        }
    }

    @Test
    @DisplayName("合法全链路：托管→交付→要求修改→再交付→验收（每步状态正确）")
    void legalFullPath() {
        ProjectView pv = fundedProject("2000");
        Funding f = lastFunding();
        assertEquals(ProjectStatus.IN_PROGRESS, pv.status(), "托管付款后应进入进行中");

        as(f.developer());
        pv = projectService.submitDeliverable(f.projectId(),
                new DeliverableRequest("首轮交付", List.of("/api/uploads/d1.zip")));
        unbind();
        assertEquals(ProjectStatus.DELIVERED, pv.status());

        as(f.client());
        pv = projectService.requestRevision(f.projectId(), new RevisionRequest("登录页样式需调整"));
        unbind();
        assertEquals(ProjectStatus.REVISION, pv.status());

        as(f.developer());
        pv = projectService.submitDeliverable(f.projectId(),
                new DeliverableRequest("二轮交付", List.of("/api/uploads/d2.zip")));
        unbind();
        assertEquals(ProjectStatus.DELIVERED, pv.status());

        as(f.client());
        pv = projectService.accept(f.projectId(), new AcceptRequest("验收通过"));
        unbind();
        assertEquals(ProjectStatus.COMPLETED, pv.status());
    }

    @Test
    @DisplayName("服务层非法动作一律 5001：重复托管/空交付验收/进行中要求修改")
    void illegalServiceActionsRejected() {
        ProjectView pv = fundedProject("3000");
        Funding f = lastFunding();

        // 已 IN_PROGRESS 再托管：IN_PROGRESS -> IN_PROGRESS 非法
        as(f.client());
        BusinessException e1 = assertThrows(BusinessException.class,
                () -> projectService.fund(f.projectId()));
        assertEquals(5001, e1.getErrorCode().getCode());
        unbind();

        // 未提交交付物直接验收：IN_PROGRESS -> COMPLETED 非法
        as(f.client());
        BusinessException e2 = assertThrows(BusinessException.class,
                () -> projectService.accept(f.projectId(), new AcceptRequest("太早了")));
        assertEquals(5001, e2.getErrorCode().getCode());
        unbind();

        // 进行中要求修改：IN_PROGRESS -> REVISION 非法
        as(f.client());
        BusinessException e3 = assertThrows(BusinessException.class,
                () -> projectService.requestRevision(f.projectId(), new RevisionRequest("太早了")));
        assertEquals(5001, e3.getErrorCode().getCode());
        unbind();
    }

    @Test
    @DisplayName("终态后一切动作 5001：完成后再更新进度/再取消均被拒")
    void actionsAfterTerminalStateRejected() throws Exception {
        fundedProject("1500");
        Funding f = lastFunding();
        deliverAndAccept(f);

        // COMPLETED 后更新进度：守卫为“当前状态不可更新进度”，同样 5001/409
        mockMvc.perform(put("/api/projects/{id}/progress", f.projectId())
                        .header("Authorization", "Bearer " + loginToken(f.developer()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new ProgressRequest(90, "收尾"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(5001));

        as(f.client());
        BusinessException be = assertThrows(BusinessException.class,
                () -> projectService.cancel(f.projectId(), new CancelProjectRequest("已完成后不可取消")));
        assertEquals(5001, be.getErrorCode().getCode());
        unbind();
    }
}
