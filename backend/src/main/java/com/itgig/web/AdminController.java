package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.common.PageResult;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.DisputeStatus;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.RechargeOrderStatus;
import com.itgig.domain.enums.RequirementStatus;
import com.itgig.domain.enums.Role;
import com.itgig.domain.enums.TransactionType;
import com.itgig.domain.enums.WithdrawStatus;
import com.itgig.dto.AdminDtos;
import com.itgig.dto.ProjectDtos;
import com.itgig.dto.RequirementDtos;
import com.itgig.dto.UserDtos;
import com.itgig.dto.WalletDtos;
import com.itgig.security.CurrentUser;
import com.itgig.security.SecurityPrincipal;
import com.itgig.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * SPEC §6.10 管理后台。整个前缀 /api/admin/** 已在 SecurityConfig 中要求 ROLE_ADMIN。
 * 控制器保持薄：管理员身份只能从 SecurityPrincipal 取（严禁前端传 adminId），
 * 审核动作的服务层入参统一为 (资源ID, 审核DTO, 管理员ID)。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    // ------------------------------------------------------------------
    // 看板统计
    // ------------------------------------------------------------------

    /** GET /api/admin/stats → 18 项运营指标 + 分类分布 + 趋势 */
    @GetMapping("/stats")
    public ApiResponse<AdminDtos.AdminStatsView> stats() {
        return ApiResponse.ok(adminService.stats());
    }

    // ------------------------------------------------------------------
    // 需求审核
    // ------------------------------------------------------------------

    /** GET /api/admin/requirements?status&q&page&size */
    @GetMapping("/requirements")
    public ApiResponse<PageResult<RequirementDtos.RequirementView>> requirements(
            @RequestParam(required = false) RequirementStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        SecurityPrincipal me = CurrentUser.require();
        return ApiResponse.ok(adminService.requirements(status, q, me, page, size));
    }

    /** POST /api/admin/requirements/{id}/approve → OPEN */
    @PostMapping("/requirements/{id}/approve")
    public ApiResponse<RequirementDtos.RequirementView> approveRequirement(@PathVariable Long id) {
        return ApiResponse.ok(adminService.approveRequirement(id, CurrentUser.require()));
    }

    /** POST /api/admin/requirements/{id}/reject {reason} → REJECTED */
    @PostMapping("/requirements/{id}/reject")
    public ApiResponse<RequirementDtos.RequirementView> rejectRequirement(
            @PathVariable Long id,
            @RequestBody(required = false) RequirementDtos.ReviewRequirementRequest body) {
        String reason = body == null ? null : body.reason();
        return ApiResponse.ok(adminService.rejectRequirement(id, reason, CurrentUser.require()));
    }

    // ------------------------------------------------------------------
    // 用户管理
    // ------------------------------------------------------------------

    /** GET /api/admin/users?role&status&q&page&size */
    @GetMapping("/users")
    public ApiResponse<PageResult<UserDtos.UserView>> users(
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminService.users(q, role, status, page, size));
    }

    /** PUT /api/admin/users/{id}/status {status}：封禁/解封/激活 */
    @PutMapping("/users/{id}/status")
    public ApiResponse<UserDtos.UserView> setUserStatus(@PathVariable Long id,
                                                        @Valid @RequestBody AdminDtos.StatusUpdateRequest req) {
        return ApiResponse.ok(adminService.setUserStatus(id, req.status()));
    }

    /** GET /api/admin/realname/pending → 待实名审核列表 */
    @GetMapping("/realname/pending")
    public ApiResponse<List<UserDtos.UserView>> pendingRealnames() {
        return ApiResponse.ok(adminService.pendingRealnames());
    }

    /** POST /api/admin/users/{id}/realname/approve → 实名通过（解锁投标门槛） */
    @PostMapping("/users/{id}/realname/approve")
    public ApiResponse<UserDtos.UserView> approveRealname(@PathVariable Long id) {
        return ApiResponse.ok(adminService.auditRealname(id, new AdminDtos.RealnameAuditRequest(true, null)));
    }

    /** POST /api/admin/users/{id}/realname/reject {reason} */
    @PostMapping("/users/{id}/realname/reject")
    public ApiResponse<UserDtos.UserView> rejectRealname(
            @PathVariable Long id,
            @RequestBody(required = false) AdminDtos.RealnameAuditRequest body) {
        String reason = body == null ? null : body.reason();
        return ApiResponse.ok(adminService.auditRealname(id, new AdminDtos.RealnameAuditRequest(false, reason)));
    }

    // ------------------------------------------------------------------
    // 提现审核
    // ------------------------------------------------------------------

    /** GET /api/admin/withdrawals?status&page&size */
    @GetMapping("/withdrawals")
    public ApiResponse<PageResult<WalletDtos.WithdrawView>> withdrawals(
            @RequestParam(required = false) WithdrawStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminService.withdrawals(status, page, size));
    }

    /**
     * POST /api/admin/withdrawals/{id}/approve：通过即真实扣减冻结额并出账，
     * 服务层内部保证托管资金守恒断言（5003）。
     */
    @PostMapping("/withdrawals/{id}/approve")
    public ApiResponse<WalletDtos.WithdrawView> approveWithdrawal(@PathVariable Long id) {
        return ApiResponse.ok(adminService.auditWithdrawal(id,
                new WalletDtos.WithdrawAuditRequest(true, null), CurrentUser.require().getUserId()));
    }

    /** POST /api/admin/withdrawals/{id}/reject {remark}：驳回则金额退回可提现余额（SPEC 锁死字段名 remark） */
    @PostMapping("/withdrawals/{id}/reject")
    public ApiResponse<WalletDtos.WithdrawView> rejectWithdrawal(
            @PathVariable Long id,
            @RequestBody(required = false) AdminDtos.WithdrawRejectRequest body) {
        String remark = body == null ? null : body.remark();
        return ApiResponse.ok(adminService.auditWithdrawal(id,
                new WalletDtos.WithdrawAuditRequest(false, remark), CurrentUser.require().getUserId()));
    }

    // ------------------------------------------------------------------
    // 充值订单审核（SPEC §11.5 Admin 增补）
    // ------------------------------------------------------------------

    /** GET /api/admin/recharge-orders?status&q&page&size → 分页 AdminRechargeOrderView（含 user:{id,nickname}） */
    @GetMapping("/recharge-orders")
    public ApiResponse<PageResult<AdminDtos.AdminRechargeOrderView>> rechargeOrders(
            @RequestParam(required = false) RechargeOrderStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminService.rechargeOrders(status, q, page, size));
    }

    /** POST /api/admin/recharge-orders/{id}/approve：审核通过 → 余额入账（confirmed_by=ADMIN） */
    @PostMapping("/recharge-orders/{id}/approve")
    public ApiResponse<AdminDtos.AdminRechargeOrderView> approveRecharge(@PathVariable Long id) {
        return ApiResponse.ok(adminService.approveRecharge(id));
    }

    /** POST /api/admin/recharge-orders/{id}/reject {remark}：驳回，无资金动作 */
    @PostMapping("/recharge-orders/{id}/reject")
    public ApiResponse<AdminDtos.AdminRechargeOrderView> rejectRecharge(
            @PathVariable Long id,
            @RequestBody(required = false) WalletDtos.RechargeRejectRequest body) {
        String remark = body == null ? null : body.remark();
        return ApiResponse.ok(adminService.rejectRecharge(id, remark));
    }

    // ------------------------------------------------------------------
    // 纠纷仲裁
    // ------------------------------------------------------------------

    /** GET /api/admin/disputes?status&page&size */
    @GetMapping("/disputes")
    public ApiResponse<PageResult<ProjectDtos.DisputeView>> disputes(
            @RequestParam(required = false) DisputeStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminService.disputes(status, page, size));
    }

    /** GET /api/admin/disputes/{id} */
    @GetMapping("/disputes/{id}")
    public ApiResponse<ProjectDtos.DisputeView> disputeDetail(@PathVariable Long id) {
        return ApiResponse.ok(adminService.disputeDetail(id));
    }

    /** POST /api/admin/disputes/{id}/resolve {resolution,refundAmount,releaseAmount,note} */
    @PostMapping("/disputes/{id}/resolve")
    public ApiResponse<ProjectDtos.DisputeView> resolveDispute(
            @PathVariable Long id,
            @Valid @RequestBody WalletDtos.ResolveDisputeRequest req) {
        return ApiResponse.ok(adminService.resolveDispute(id, req, CurrentUser.require().getUserId()));
    }

    // ------------------------------------------------------------------
    // 项目 / 流水 / 平台参数
    // ------------------------------------------------------------------

    /** GET /api/admin/projects?status&q&page&size */
    @GetMapping("/projects")
    public ApiResponse<PageResult<ProjectDtos.ProjectView>> projects(
            @RequestParam(required = false) ProjectStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        SecurityPrincipal me = CurrentUser.require();
        return ApiResponse.ok(adminService.projects(status, q, me, page, size));
    }

    /**
     * GET /api/admin/transactions?userId&type&page&size。
     * 此处 userId 是「查询条件」（管理员查他人账本），不是身份来源，符合 SPEC 只读审计语义。
     */
    @GetMapping("/transactions")
    public ApiResponse<PageResult<WalletDtos.TransactionView>> transactions(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminService.transactions(userId, type, page, size));
    }

    /** GET /api/admin/settings */
    @GetMapping("/settings")
    public ApiResponse<AdminDtos.SettingsView> settings() {
        return ApiResponse.ok(adminService.settings());
    }

    /** PUT /api/admin/settings {platformFeeRate,autoReview,withdrawMinAmount,withdrawFeeRate} */
    @PutMapping("/settings")
    public ApiResponse<AdminDtos.SettingsView> updateSettings(
            @Valid @RequestBody AdminDtos.UpdateSettingsRequest req) {
        return ApiResponse.ok(adminService.updateSettings(req));
    }
}
