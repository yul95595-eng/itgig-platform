package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.common.PageResult;
import com.itgig.domain.enums.RequirementStatus;
import com.itgig.dto.ProposalDtos.ProposalView;
import com.itgig.dto.RequirementDtos.CancelRequest;
import com.itgig.dto.RequirementDtos.PublishRequirementRequest;
import com.itgig.dto.RequirementDtos.RequirementView;
import com.itgig.dto.RequirementDtos.UpdateRequirementRequest;
import com.itgig.security.CurrentUser;
import com.itgig.service.ProposalService;
import com.itgig.service.RequirementService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * SPEC §6.3 需求端点。
 * 公开范围（SecurityConfig）：GET /api/requirements/**（列表+详情游客可浏览，
 * 详情页 view_count 自增）；发布/修改/取消的角色与所有权校验全部在 RequirementService 内部完成。
 * 参数形态锁死（§6.7 注）：写接口一律 JSON body，分页/筛选仅 GET query。
 */
@RestController
@RequestMapping("/api/requirements")
public class RequirementController {

    private final RequirementService requirementService;
    private final ProposalService proposalService;

    public RequirementController(RequirementService requirementService, ProposalService proposalService) {
        this.requirementService = requirementService;
        this.proposalService = proposalService;
    }

    /** 发布：autoReview 开关决定 PENDING_REVIEW 或直接 OPEN（§5.5 / §6.3） */
    @PostMapping
    public ApiResponse<RequirementView> publish(@Valid @RequestBody PublishRequirementRequest req) {
        // 预算区间业务预校验（budgetMax>=budgetMin），非法 → 400（1002）
        req.validateBudget();
        return ApiResponse.ok(requirementService.publish(req));
    }

    /** 公开列表：status/category/q/skillTag/budgetMin/budgetMax/sort(latest|budgetDesc|budgetAsc|mostBid) */
    @GetMapping
    public ApiResponse<PageResult<RequirementView>> list(
            @RequestParam(required = false) RequirementStatus status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String skillTag,
            @RequestParam(required = false) BigDecimal budgetMin,
            @RequestParam(required = false) BigDecimal budgetMax,
            @RequestParam(required = false, defaultValue = "latest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(requirementService.page(
                status, category, q, skillTag, budgetMin, budgetMax, sort, page, size));
    }

    /** 我的需求（CLIENT）：身份取自 SecurityPrincipal，不接受参数传 userId */
    @GetMapping("/mine")
    public ApiResponse<PageResult<RequirementView>> mine(
            @RequestParam(required = false) RequirementStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(requirementService.mine(CurrentUser.userId(), status, page, size));
    }

    /** 详情：公开可看，view_count 自增 */
    @GetMapping("/{id}")
    public ApiResponse<RequirementView> detail(@PathVariable Long id) {
        return ApiResponse.ok(requirementService.detail(id));
    }

    /** 修改：仅作者，且仅 PENDING_REVIEW/OPEN 可改（服务内校验） */
    @PutMapping("/{id}")
    public ApiResponse<RequirementView> update(@PathVariable Long id,
                                               @Valid @RequestBody UpdateRequirementRequest req) {
        return ApiResponse.ok(requirementService.update(id, req));
    }

    /** 取消：OPEN → CANCELLED（状态机守卫，非法流转 5001/409） */
    @PostMapping("/{id}/cancel")
    public ApiResponse<RequirementView> cancel(@PathVariable Long id,
                                               @RequestBody(required = false) CancelRequest req) {
        return ApiResponse.ok(requirementService.cancel(id, req == null ? new CancelRequest(null) : req));
    }

    /** 需求下的投标列表：仅需求作者可见（服务内做所有权校验与联系方式脱敏） */
    @GetMapping("/{id}/proposals")
    public ApiResponse<List<ProposalView>> proposals(@PathVariable Long id) {
        return ApiResponse.ok(proposalService.forRequirement(id));
    }
}
