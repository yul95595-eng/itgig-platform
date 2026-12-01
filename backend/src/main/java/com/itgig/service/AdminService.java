package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.Project;
import com.itgig.domain.entity.RechargeOrder;
import com.itgig.domain.entity.Requirement;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.RechargeOrderStatus;
import com.itgig.domain.enums.DisputeStatus;
import com.itgig.domain.enums.NotificationType;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.RequirementCategory;
import com.itgig.domain.enums.RequirementStatus;
import com.itgig.domain.enums.Role;
import com.itgig.domain.enums.TransactionType;
import com.itgig.domain.enums.WithdrawStatus;
import com.itgig.dto.AdminDtos;
import com.itgig.dto.ProjectDtos;
import com.itgig.dto.RequirementDtos;
import com.itgig.dto.UserDtos;
import com.itgig.dto.WalletDtos;
import com.itgig.repository.DisputeRepository;
import com.itgig.repository.ProjectRepository;
import com.itgig.repository.ProposalRepository;
import com.itgig.repository.RechargeOrderRepository;
import com.itgig.repository.RequirementRepository;
import com.itgig.repository.UserRepository;
import com.itgig.repository.WalletRepository;
import com.itgig.repository.WalletTransactionRepository;
import com.itgig.repository.WithdrawalRequestRepository;
import com.itgig.domain.entity.WithdrawalRequest;
import com.itgig.security.SecurityPrincipal;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SPEC §6.10 管理后台。
 * 关键业务规则（中文注释说明）：
 * 1) 本服务只被 /api/admin/** 控制器调用，角色防线由 SecurityConfig hasRole('ADMIN') 保证；
 *    审核人 id 一律取自 SecurityPrincipal，不接受请求体传入（防止伪装管理员）；
 * 2) 审核动作全部委托给领域服务（RequirementService/UserService/WalletService/DisputeService），
 *    AdminService 只做编排与统计组装，不复制业务规则；
 * 3) 看板字段名严格对齐 SPEC §6.10（见 AdminDtos.AdminStatsView）。
 */
@Service
public class AdminService {

    private final UserRepository userRepository;
    private final RequirementRepository requirementRepository;
    private final ProjectRepository projectRepository;
    private final ProposalRepository proposalRepository;
    private final WithdrawalRequestRepository withdrawRepository;
    private final DisputeRepository disputeRepository;
    private final WalletTransactionRepository txnRepository;
    private final RequirementService requirementService;
    private final UserService userService;
    private final WalletService walletService;
    private final GrowthService growthService;
    private final PlatformSettingsService settingsService;
    private final DisputeService disputeService;
    private final ProjectService projectService;
    private final NotificationService notificationService;
    private final RechargeOrderService rechargeOrderService;
    private final RechargeOrderRepository rechargeOrderRepository;
    private final WalletRepository walletRepository;

    public AdminService(UserRepository userRepository,
                        RequirementRepository requirementRepository,
                        ProjectRepository projectRepository,
                        ProposalRepository proposalRepository,
                        WithdrawalRequestRepository withdrawRepository,
                        DisputeRepository disputeRepository,
                        WalletTransactionRepository txnRepository,
                        RequirementService requirementService,
                        UserService userService,
                        WalletService walletService,
                        GrowthService growthService,
                        PlatformSettingsService settingsService,
                        DisputeService disputeService,
                        ProjectService projectService,
                        NotificationService notificationService,
                        RechargeOrderService rechargeOrderService,
                        RechargeOrderRepository rechargeOrderRepository,
                        WalletRepository walletRepository) {
        this.userRepository = userRepository;
        this.requirementRepository = requirementRepository;
        this.projectRepository = projectRepository;
        this.proposalRepository = proposalRepository;
        this.withdrawRepository = withdrawRepository;
        this.disputeRepository = disputeRepository;
        this.txnRepository = txnRepository;
        this.requirementService = requirementService;
        this.userService = userService;
        this.walletService = walletService;
        this.growthService = growthService;
        this.settingsService = settingsService;
        this.disputeService = disputeService;
        this.projectService = projectService;
        this.notificationService = notificationService;
        this.rechargeOrderService = rechargeOrderService;
        this.rechargeOrderRepository = rechargeOrderRepository;
        this.walletRepository = walletRepository;
    }

    // ------------------------------------------------------------------
    // 看板统计（§6.10 GET /api/admin/stats）
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AdminDtos.AdminStatsView stats() {
        long totalUsers = userRepository.count();
        long totalClients = userRepository.countByRole(Role.CLIENT);
        long totalDevelopers = userRepository.countByRole(Role.DEVELOPER);
        long totalAdmins = userRepository.countByRole(Role.ADMIN);
        long totalRequirements = requirementRepository.count();
        long openRequirements = requirementRepository.countByStatus(RequirementStatus.OPEN);
        long pendingModeration = requirementRepository.countByStatus(RequirementStatus.PENDING_REVIEW);
        long totalProjects = projectRepository.count();
        long completedProjects = projectRepository.countByStatus(ProjectStatus.COMPLETED);
        long activeProjects = projectRepository.countByStatus(ProjectStatus.IN_PROGRESS)
                + projectRepository.countByStatus(ProjectStatus.DELIVERED)
                + projectRepository.countByStatus(ProjectStatus.REVISION)
                + projectRepository.countByStatus(ProjectStatus.DISPUTED);
        BigDecimal gmv = scale2(projectRepository.sumGmv());
        BigDecimal platformRevenue = scale2(txnRepository.sumPlatformRevenue());
        BigDecimal pendingWithdrawAmount = scale2(withdrawRepository.sumPendingAmount());
        long pendingRealname = userRepository.findByRealnameStatus(RealnameStatus.PENDING).size();
        long pendingDisputes = disputeRepository.countByStatus(DisputeStatus.OPEN);
        long totalProposals = proposalRepository.count();

        List<AdminDtos.CategoryCount> categoryDistribution = new ArrayList<>();
        for (Object[] row : requirementRepository.countGroupByCategory()) {
            String name = row[0] instanceof RequirementCategory c ? c.name() : String.valueOf(row[0]);
            categoryDistribution.add(new AdminDtos.CategoryCount(name, ((Number) row[1]).longValue()));
        }

        List<AdminDtos.TrendPoint> trend = buildTrend(14);

        // §11.5 资源点体系统计（单位：资源点）
        BigDecimal totalPointsInCirculation = scale2(walletRepository.sumBalancePlusFrozen());
        BigDecimal pendingRechargeAmount = scale2(
                rechargeOrderRepository.sumPointsByStatus(RechargeOrderStatus.PENDING));
        BigDecimal rechargedPoints = scale2(
                rechargeOrderRepository.sumPointsByStatus(RechargeOrderStatus.PAID));

        return new AdminDtos.AdminStatsView(totalUsers, totalClients, totalDevelopers,
                totalRequirements, openRequirements, totalProjects, activeProjects, completedProjects,
                gmv, platformRevenue, pendingWithdrawAmount, pendingModeration,
                pendingRealname, pendingDisputes, totalAdmins, totalProposals,
                categoryDistribution, trend,
                totalPointsInCirculation, pendingRechargeAmount, rechargedPoints);
    }

    /** 近 N 天趋势：新需求数 + 项目成交额（GMV 口径），内存分组（毕设数据量可接受） */
    private List<AdminDtos.TrendPoint> buildTrend(int days) {
        LocalDate today = LocalDate.now();
        LocalDateTime from = today.minusDays(days - 1L).atStartOfDay();
        Map<LocalDate, long[]> reqCountByDay = new LinkedHashMap<>();
        for (Requirement r : requirementRepository.findAll(byCreatedAt(from))) {
            LocalDate d = r.getCreatedAt().toLocalDate();
            reqCountByDay.computeIfAbsent(d, k -> new long[1])[0]++;
        }
        Map<LocalDate, BigDecimal[]> gmvByDay = new LinkedHashMap<>();
        for (Project p : projectRepository.findAll(byCreatedAt(from))) {
            LocalDate d = p.getCreatedAt().toLocalDate();
            BigDecimal price = p.getAgreedPrice() == null ? BigDecimal.ZERO : p.getAgreedPrice();
            gmvByDay.computeIfAbsent(d, k -> new BigDecimal[]{BigDecimal.ZERO})[0] =
                    gmvByDay.get(d)[0].add(price);
        }
        List<AdminDtos.TrendPoint> out = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            LocalDate d = today.minusDays(days - 1L - i);
            long count = reqCountByDay.containsKey(d) ? reqCountByDay.get(d)[0] : 0L;
            BigDecimal amount = gmvByDay.containsKey(d) ? scale2(gmvByDay.get(d)[0]) : BigDecimal.ZERO;
            out.add(new AdminDtos.TrendPoint(d, count, amount));
        }
        return out;
    }

    private static <T> Specification<T> byCreatedAt(LocalDateTime from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    // ------------------------------------------------------------------
    // 需求审核（§6.10）
    // ------------------------------------------------------------------

    /**
     * §6.10 GET /api/admin/requirements?status&q&page&size。
     * status 省略时返回全部状态需求（默认审核场景前端传 PENDING_REVIEW）；
     * q 对标题/描述做模糊匹配。
     */
    @Transactional(readOnly = true)
    public PageResult<RequirementDtos.RequirementView> requirements(RequirementStatus status, String q,
                                                                    SecurityPrincipal me,
                                                                    int page, int size) {
        Specification<Requirement> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim() + "%";
                ps.add(cb.or(cb.like(root.get("title"), like), cb.like(root.get("description"), like)));
            }
            return ps.isEmpty() ? cb.conjunction() : cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Requirement> result = requirementRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), clamp(size), Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, r -> requirementService.view(r, me));
    }

    @Transactional
    public RequirementDtos.RequirementView approveRequirement(Long id, SecurityPrincipal me) {
        Requirement r = requirementService.approve(id);
        return requirementService.view(r, me);
    }

    @Transactional
    public RequirementDtos.RequirementView rejectRequirement(Long id, String reason, SecurityPrincipal me) {
        Requirement r = requirementService.reject(id, reason);
        return requirementService.view(r, me);
    }

    // ------------------------------------------------------------------
    // 用户管理（§6.10）
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResult<UserDtos.UserView> users(String q, Role role, AccountStatus status, int page, int size) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim() + "%";
                ps.add(cb.or(
                        cb.like(root.get("username"), like),
                        cb.like(root.get("nickname"), like),
                        cb.like(root.get("email"), like)));
            }
            if (role != null) {
                Join<Object, Object> roles = root.join("roleRecords");
                ps.add(cb.equal(roles.get("role"), role));
            }
            // §6.10 users?status：账号状态过滤
            if (status != null) {
                ps.add(cb.equal(root.get("accountStatus"), status));
            }
            return ps.isEmpty() ? cb.conjunction() : cb.and(ps.toArray(new Predicate[0]));
        };
        Page<User> result = userRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), clamp(size), Sort.by(Sort.Direction.ASC, "id")));
        // 管理员列表可见余额（showBalance=true）
        return PageResult.of(result, u -> userService.view(u, true));
    }

    @Transactional
    public UserDtos.UserView setUserStatus(Long userId, AccountStatus status) {
        User u = userService.setAccountStatus(userId, status);
        notificationService.notify(userId, NotificationType.ADMIN,
                "账号状态变更",
                "您的账号状态已调整为：" + status.getLabel() + "。如有疑问请联系平台客服。",
                null);
        return userService.view(u, false);
    }

    // ------------------------------------------------------------------
    // 实名审核（§6.10）
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<UserDtos.UserView> pendingRealnames() {
        List<UserDtos.UserView> out = new ArrayList<>();
        for (User u : userRepository.findByRealnameStatus(RealnameStatus.PENDING)) {
            out.add(userService.view(u, false));
        }
        return out;
    }

    @Transactional
    public UserDtos.UserView auditRealname(Long userId, AdminDtos.RealnameAuditRequest req) {
        User u;
        if (req.approve()) {
            u = userService.approveRealname(userId);
        } else {
            if (req.reason() == null || req.reason().isBlank()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "驳回实名认证必须填写理由");
            }
            u = userService.rejectRealname(userId, req.reason());
        }
        notificationService.notify(userId, NotificationType.ADMIN,
                req.approve() ? "实名认证已通过" : "实名认证被驳回",
                req.approve() ? "恭喜，您已完成实名认证，可以参与实名门槛类操作。"
                        : "驳回原因：" + req.reason(),
                null);
        return userService.view(u, false);
    }

    // ------------------------------------------------------------------
    // 提现审核（§6.10）
    // ------------------------------------------------------------------

    /**
     * §6.10 GET /api/admin/withdrawals?status&page&size。
     * status 省略时展示全部提现单（id 倒序）；手续费按申请人当前等级费率展示。
     */
    @Transactional(readOnly = true)
    public PageResult<WalletDtos.WithdrawView> withdrawals(WithdrawStatus status, int page, int size) {
        Specification<WithdrawalRequest> spec = (root, query, cb) ->
                status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
        Page<WithdrawalRequest> result = withdrawRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), clamp(size), Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, wr -> WalletService.toView(wr,
                growthService.withdrawFeeRate(growthService.levelOfUser(wr.getUserId()))));
    }

    @Transactional
    public WalletDtos.WithdrawView auditWithdrawal(Long withdrawalId,
                                                  WalletDtos.WithdrawAuditRequest req,
                                                  Long adminId) {
        WithdrawalRequest wr;
        if (req.approve()) {
            wr = walletService.approveWithdraw(withdrawalId, adminId, req.reason());
        } else {
            if (req.reason() == null || req.reason().isBlank()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "驳回提现必须填写原因");
            }
            wr = walletService.rejectWithdraw(withdrawalId, adminId, req.reason());
        }
        notificationService.notify(wr.getUserId(), NotificationType.PAYMENT,
                req.approve() ? "提现申请已通过" : "提现申请被驳回",
                req.approve() ? "提现 " + wr.getAmount().toPlainString() + " 资源点已受理，将尽快打款。"
                        : "驳回原因：" + req.reason() + "，金额已退回可提现余额。",
                "/wallet");
        BigDecimal feeRate = growthService.withdrawFeeRate(growthService.levelOfUser(wr.getUserId()));
        return WalletService.toView(wr, feeRate);
    }

    // ------------------------------------------------------------------
    // 纠纷仲裁（§6.10 → DisputeService）
    // ------------------------------------------------------------------

    /** §6.10 GET /api/admin/disputes?status&page&size（分页） */
    @Transactional(readOnly = true)
    public PageResult<ProjectDtos.DisputeView> disputes(DisputeStatus status, int page, int size) {
        return disputeService.page(status, page, size);
    }

    @Transactional(readOnly = true)
    public ProjectDtos.DisputeView disputeDetail(Long id) {
        return disputeService.detail(id);
    }

    @Transactional
    public ProjectDtos.DisputeView resolveDispute(Long id, WalletDtos.ResolveDisputeRequest req, Long adminId) {
        return disputeService.resolve(id, req, adminId);
    }

    // ------------------------------------------------------------------
    // 项目 / 流水 / 平台参数（§6.10）
    // ------------------------------------------------------------------

    /** §6.10 GET /api/admin/projects?status&q&page&size；q 匹配项目号/标题 */
    @Transactional(readOnly = true)
    public PageResult<ProjectDtos.ProjectView> projects(ProjectStatus status, String q, SecurityPrincipal me,
                                                        int page, int size) {
        Specification<Project> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim() + "%";
                ps.add(cb.or(cb.like(root.get("projectNo"), like), cb.like(root.get("title"), like)));
            }
            return ps.isEmpty() ? cb.conjunction() : cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Project> result = projectRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), clamp(size), Sort.by(Sort.Direction.DESC, "id")));
        // 管理端项目视图复用 ProjectService.view（actions 按管理员视角计算）
        return PageResult.of(result, p -> projectService.view(p, me));
    }

    @Transactional(readOnly = true)
    public PageResult<WalletDtos.TransactionView> transactions(Long userId, TransactionType type,
                                                               int page, int size) {
        return walletService.transactions(userId, type, page, size);
    }

    @Transactional(readOnly = true)
    public AdminDtos.SettingsView settings() {
        return settingsService.view();
    }

    @Transactional
    public AdminDtos.SettingsView updateSettings(AdminDtos.UpdateSettingsRequest req) {
        return settingsService.update(req);
    }

    // ------------------------------------------------------------------
    // 充值订单审核（SPEC §11.5 Admin 增补）
    // ------------------------------------------------------------------

    /**
     * GET /api/admin/recharge-orders?status&q&page&size。
     * q 同时模糊匹配订单号与下单人用户名/昵称（先查用户 id 集合再做 or 条件）。
     */
    @Transactional(readOnly = true)
    public PageResult<AdminDtos.AdminRechargeOrderView> rechargeOrders(RechargeOrderStatus status, String q,
                                                                       int page, int size) {
        List<Long> matchedUserIds = null;
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim() + "%";
            Specification<User> uspec = (root, query, cb) -> cb.or(
                    cb.like(root.get("username"), like),
                    cb.like(root.get("nickname"), like));
            matchedUserIds = userRepository.findAll(uspec).stream()
                    .map(User::getId)
                    .collect(java.util.stream.Collectors.toList());
        }
        final List<Long> userIds = matchedUserIds;
        Specification<RechargeOrder> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (q != null && !q.isBlank()) {
                List<Predicate> ors = new ArrayList<>();
                ors.add(cb.like(root.get("orderNo"), "%" + q.trim() + "%"));
                if (userIds != null && !userIds.isEmpty()) {
                    ors.add(root.get("userId").in(userIds));
                }
                ps.add(cb.or(ors.toArray(new Predicate[0])));
            }
            return ps.isEmpty() ? cb.conjunction() : cb.and(ps.toArray(new Predicate[0]));
        };
        Page<RechargeOrder> result = rechargeOrderRepository.findAll(spec,
                PageRequest.of(Math.max(page, 0), clamp(size), Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, this::toAdminRechargeView);
    }

    /** POST /api/admin/recharge-orders/{id}/approve：审核通过 → 到账（§11.4.3，confirmed_by=ADMIN） */
    @Transactional
    public AdminDtos.AdminRechargeOrderView approveRecharge(Long orderId) {
        RechargeOrder o = rechargeOrderService.approveByAdmin(orderId);
        notificationService.notify(o.getUserId(), NotificationType.PAYMENT,
                "充值已到账",
                "充值订单 " + o.getOrderNo() + " 已通过管理员审核，"
                        + o.getPoints().toPlainString() + " 资源点已入账。",
                "/wallet");
        return toAdminRechargeView(o);
    }

    /** POST /api/admin/recharge-orders/{id}/reject {remark}：驳回，无资金动作（§11.4.3） */
    @Transactional
    public AdminDtos.AdminRechargeOrderView rejectRecharge(Long orderId, String remark) {
        RechargeOrder o = rechargeOrderService.rejectByAdmin(orderId, remark);
        notificationService.notify(o.getUserId(), NotificationType.PAYMENT,
                "充值订单被驳回",
                "充值订单 " + o.getOrderNo() + " 已被驳回。"
                        + (remark == null || remark.isBlank() ? "" : "原因：" + remark),
                "/wallet");
        return toAdminRechargeView(o);
    }

    private AdminDtos.AdminRechargeOrderView toAdminRechargeView(RechargeOrder o) {
        String nickname = userRepository.findById(o.getUserId())
                .map(User::getNickname)
                .orElse("user#" + o.getUserId());
        return new AdminDtos.AdminRechargeOrderView(o.getId(), o.getOrderNo(),
                WalletService.money(o.getPoints()),
                WalletService.money(o.getExchangeRate()),
                WalletService.money(o.getAmountCny()),
                o.getStatus(), o.getStatus().getLabel(), o.getPayChannel(),
                o.getQrUrl(), o.getNote(), o.getConfirmedBy(),
                o.getPaidAt(), o.getCreatedAt(),
                new AdminDtos.RechargeOrderUserView(o.getUserId(), nickname));
    }

    private static int clamp(int size) {
        return Math.min(Math.max(size, 1), 100);
    }

    private static BigDecimal scale2(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : v.setScale(2, RoundingMode.HALF_UP);
    }
}
