package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.common.PageResult;
import com.itgig.domain.enums.ProposalStatus;
import com.itgig.dto.ProjectDtos.ProjectView;
import com.itgig.dto.ProposalDtos.CreateProposalRequest;
import com.itgig.dto.ProposalDtos.ProposalView;
import com.itgig.dto.ProposalDtos.RejectProposalRequest;
import com.itgig.security.CurrentUser;
import com.itgig.service.ProposalService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * SPEC §6.4 投标端点。
 * §5.5 全部规则（实名门槛 2003、不可自投 4007、一人一标 4005、需求须 OPEN 4006）
 * 由 ProposalService 内部执行；控制器只做参数绑定与委托。
 */
@RestController
@RequestMapping("/api")
public class ProposalController {

    private final ProposalService proposalService;

    public ProposalController(ProposalService proposalService) {
        this.proposalService = proposalService;
    }

    /** 投标：DEVELOPER + 已实名（未实名 403/2003） */
    @PostMapping("/requirements/{id}/proposals")
    public ApiResponse<ProposalView> bid(@PathVariable Long id,
                                         @Valid @RequestBody CreateProposalRequest req) {
        return ApiResponse.ok(proposalService.bid(id, req));
    }

    /** 修改投标：仅本人、仅 SUBMITTED 状态 */
    @PutMapping("/proposals/{id}")
    public ApiResponse<ProposalView> update(@PathVariable Long id,
                                            @Valid @RequestBody CreateProposalRequest req) {
        return ApiResponse.ok(proposalService.update(id, req));
    }

    /** 选标（需求作者）：data 形态按 SPEC 锁死为 {project: ProjectView} */
    @PostMapping("/proposals/{id}/accept")
    public ApiResponse<Map<String, ProjectView>> accept(@PathVariable Long id) {
        return ApiResponse.ok(Map.of("project", proposalService.accept(id)));
    }

    /** 拒绝投标（需求作者）：body {reason?} 可缺省 */
    @PostMapping("/proposals/{id}/reject")
    public ApiResponse<ProposalView> reject(@PathVariable Long id,
                                            @RequestBody(required = false) RejectProposalRequest req) {
        return ApiResponse.ok(proposalService.reject(id, req == null ? null : req.reason()));
    }

    /** 撤回投标（投标作者）：仅 SUBMITTED 可撤 */
    @PostMapping("/proposals/{id}/withdraw")
    public ApiResponse<ProposalView> withdraw(@PathVariable Long id) {
        return ApiResponse.ok(proposalService.withdraw(id));
    }

    /** 我的投标（DEVELOPER） */
    @GetMapping("/proposals/mine")
    public ApiResponse<PageResult<ProposalView>> mine(
            @RequestParam(required = false) ProposalStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(proposalService.mine(CurrentUser.userId(), status, page, size));
    }

    /** 投标详情：仅相关方（作者或对应需求客户），服务内校验 */
    @GetMapping("/proposals/{id}")
    public ApiResponse<ProposalView> detail(@PathVariable Long id) {
        return ApiResponse.ok(proposalService.detail(id));
    }
}
