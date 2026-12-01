package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.common.PageResult;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.dto.ProjectDtos.AcceptRequest;
import com.itgig.dto.ProjectDtos.CancelProjectRequest;
import com.itgig.dto.ProjectDtos.CreateDisputeRequest;
import com.itgig.dto.ProjectDtos.DashboardView;
import com.itgig.dto.ProjectDtos.DeliverableRequest;
import com.itgig.dto.ProjectDtos.ProgressRequest;
import com.itgig.dto.ProjectDtos.ProjectView;
import com.itgig.dto.ProjectDtos.RevisionRequest;
import com.itgig.dto.ProjectDtos.DisputeView;
import com.itgig.security.CurrentUser;
import com.itgig.security.SecurityPrincipal;
import com.itgig.service.DisputeService;
import com.itgig.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * SPEC §6.5 项目（订单）端点。
 * §5.1 状态机（PENDING_FUNDING→IN_PROGRESS→DELIVERED⇄REVISION→COMPLETED，
 * 分支 CANCELLED/DISPUTED）与双方身份校验（requireParty）全部在 ProjectService 内部；
 * 非法流转 5001/409。资金动作（托管/放款/退款）在 Escrow/Settlement 服务链路上，
 * 控制器不感知任何金额参数——托管金额来自选标快照，防止客户端篡改。
 */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;
    private final DisputeService disputeService;

    public ProjectController(ProjectService projectService, DisputeService disputeService) {
        this.projectService = projectService;
        this.disputeService = disputeService;
    }

    /** 我的项目：role=client|developer（当前登录者视角），status 可选 */
    @GetMapping("/mine")
    public ApiResponse<PageResult<ProjectView>> mine(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) ProjectStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(projectService.mine(role, status, page, size));
    }

    /** 工作台统计（§6.5 dashboard 12 字段） */
    @GetMapping("/dashboard")
    public ApiResponse<DashboardView> dashboard() {
        return ApiResponse.ok(projectService.dashboard());
    }

    /** 详情：仅项目双方（含管理员放行逻辑在服务内），返回 timeline/deliverables/actions */
    @GetMapping("/{id}")
    public ApiResponse<ProjectView> detail(@PathVariable Long id) {
        return ApiResponse.ok(projectService.detail(id));
    }

    /** 托管付款（客户）：body 为 {}，金额取项目快照；成功后 IN_PROGRESS */
    @PostMapping("/{id}/escrow")
    public ApiResponse<ProjectView> fund(@PathVariable Long id) {
        return ApiResponse.ok(projectService.fund(id));
    }

    /** 更新进度（开发者）：仅 IN_PROGRESS/REVISION */
    @PutMapping("/{id}/progress")
    public ApiResponse<ProjectView> progress(@PathVariable Long id,
                                             @Valid @RequestBody ProgressRequest req) {
        return ApiResponse.ok(projectService.updateProgress(id, req));
    }

    /** 提交交付物（开发者）：→ DELIVERED，round+1 */
    @PostMapping("/{id}/deliverables")
    public ApiResponse<ProjectView> deliver(@PathVariable Long id,
                                            @Valid @RequestBody DeliverableRequest req) {
        return ApiResponse.ok(projectService.submitDeliverable(id, req));
    }

    /** 验收放款（客户）：结算+分账+守恒断言在服务内；body 可选 */
    @PostMapping("/{id}/accept")
    public ApiResponse<ProjectView> accept(@PathVariable Long id,
                                           @RequestBody(required = false) AcceptRequest req) {
        return ApiResponse.ok(projectService.accept(id, req));
    }

    /** 要求修改（客户）：DELIVERED → REVISION */
    @PostMapping("/{id}/request-revision")
    public ApiResponse<ProjectView> requestRevision(@PathVariable Long id,
                                                    @Valid @RequestBody RevisionRequest req) {
        return ApiResponse.ok(projectService.requestRevision(id, req));
    }

    /** 取消项目（双方）：已托管则退款（守恒由 WalletService 断言） */
    @PostMapping("/{id}/cancel")
    public ApiResponse<ProjectView> cancel(@PathVariable Long id,
                                           @RequestBody(required = false) CancelProjectRequest req) {
        return ApiResponse.ok(projectService.cancel(id,
                req == null ? new CancelProjectRequest(null) : req));
    }

    /** 发起纠纷（双方）：进行中状态 → DISPUTED */
    @PostMapping("/{id}/disputes")
    public ApiResponse<DisputeView> createDispute(@PathVariable Long id,
                                                  @Valid @RequestBody CreateDisputeRequest req) {
        SecurityPrincipal me = CurrentUser.require();
        return ApiResponse.ok(disputeService.create(id, req, me));
    }
}
