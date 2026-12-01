package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.ChatMessage;
import com.itgig.domain.entity.Project;
import com.itgig.domain.entity.ProjectDeliverable;
import com.itgig.domain.entity.Requirement;
import com.itgig.domain.entity.Review;
import com.itgig.domain.entity.User;
import com.itgig.domain.entity.Wallet;
import com.itgig.domain.enums.DeliverableStatus;
import com.itgig.domain.enums.NotificationType;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.RequirementStatus;
import com.itgig.domain.enums.ReviewDirection;
import com.itgig.domain.enums.Role;
import com.itgig.dto.ProjectDtos.AcceptRequest;
import com.itgig.dto.ProjectDtos.CancelProjectRequest;
import com.itgig.dto.ProjectDtos.DashboardView;
import com.itgig.dto.ProjectDtos.DeliverableView;
import com.itgig.dto.ProjectDtos.ProgressRequest;
import com.itgig.dto.ProjectDtos.ProjectActions;
import com.itgig.dto.ProjectDtos.ProjectView;
import com.itgig.dto.ProjectDtos.RevisionRequest;
import com.itgig.dto.ProjectDtos.TimelineItem;
import com.itgig.repository.ChatMessageRepository;
import com.itgig.repository.ProjectDeliverableRepository;
import com.itgig.repository.ProjectRepository;
import com.itgig.repository.ProposalRepository;
import com.itgig.repository.RequirementRepository;
import com.itgig.repository.ReviewRepository;
import com.itgig.repository.UserRepository;
import com.itgig.security.CurrentUser;
import com.itgig.security.SecurityPrincipal;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 项目（成交订单）全生命周期（SPEC §5.1 / §5.2 / §6.5）。
 * 状态流转一律走 ProjectStatus.canTransitTo()，非法流转 5001（HTTP 409）：
 *  PENDING_FUNDING →(托管付款)→ IN_PROGRESS →(交付)→ DELIVERED →(验收)→ COMPLETED
 *  DELIVERED →(要求修改)→ REVISION →(重新交付)→ DELIVERED；各阶段可 CANCELLED / DISPUTED。
 * 资金动作全部委托 WalletService（不可变账本 + 守恒断言），本类只做状态与编排。
 */
@Service
public class ProjectService {

    private final ProjectRepository repo;
    private final ProjectDeliverableRepository deliverableRepo;
    private final RequirementService requirementService;
    private final WalletService walletService;
    private final GrowthService growthService;
    private final NotificationService notificationService;
    private final ViewMapper viewMapper;
    private final UserRepository userRepo;
    private final RequirementRepository requirementRepo;
    private final ProposalRepository proposalRepo;
    private final ReviewRepository reviewRepo;
    private final ChatMessageRepository chatMessageRepo;
    private final PlatformSettingsService settingsService;

    public ProjectService(ProjectRepository repo,
                          ProjectDeliverableRepository deliverableRepo,
                          RequirementService requirementService,
                          WalletService walletService,
                          GrowthService growthService,
                          NotificationService notificationService,
                          ViewMapper viewMapper,
                          UserRepository userRepo,
                          RequirementRepository requirementRepo,
                          ProposalRepository proposalRepo,
                          ReviewRepository reviewRepo,
                          ChatMessageRepository chatMessageRepo,
                          PlatformSettingsService settingsService) {
        this.repo = repo;
        this.deliverableRepo = deliverableRepo;
        this.requirementService = requirementService;
        this.walletService = walletService;
        this.growthService = growthService;
        this.notificationService = notificationService;
        this.viewMapper = viewMapper;
        this.userRepo = userRepo;
        this.requirementRepo = requirementRepo;
        this.proposalRepo = proposalRepo;
        this.reviewRepo = reviewRepo;
        this.chatMessageRepo = chatMessageRepo;
        this.settingsService = settingsService;
    }

    /** 项目状态机守卫：非法流转 → 5001（HTTP 409） */
    public static void assertTransit(ProjectStatus from, ProjectStatus to) {
        if (!from.canTransitTo(to)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "项目状态不允许从 " + from.getLabel() + " 流转到 " + to.getLabel());
        }
    }

    @Transactional(readOnly = true)
    public Project require(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "项目不存在: " + id));
    }

    /** 双方（或管理员）才可操作项目；越权 → 403 */
    public void requireParty(Project p, SecurityPrincipal me) {
        if (!me.isAdmin()
                && !p.getClientId().equals(me.getUserId())
                && !p.getDeveloperId().equals(me.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有项目双方可以操作该项目");
        }
    }

    // ------------------------------------------------------------------
    // §5.2 托管付款：PENDING_FUNDING → IN_PROGRESS
    // ------------------------------------------------------------------

    @Transactional
    public ProjectView fund(Long id) {
        Project p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        if (!p.getClientId().equals(me.getUserId()) && !me.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有客户可以托管付款");
        }
        assertTransit(p.getStatus(), ProjectStatus.IN_PROGRESS);
        // 余额校验 + 冻结由 WalletService 完成（不足 5002，全程账本记录）
        walletService.freezeEscrow(p.getClientId(), p.getEscrowAmount(), p.getId());
        LocalDateTime now = LocalDateTime.now();
        p.setStatus(ProjectStatus.IN_PROGRESS);
        p.setFundedAt(now);
        p.setStartedAt(now);
        Project saved = repo.save(p);
        notificationService.notify(saved.getDeveloperId(), NotificationType.PROJECT,
                "托管付款已完成：" + saved.getTitle(),
                "资金已进入平台托管，请开始开发。", "/projects/" + saved.getId());
        return view(saved, me);
    }

    // ------------------------------------------------------------------
    // §6.5 更新进度（仅开发者，IN_PROGRESS / REVISION）
    // ------------------------------------------------------------------

    @Transactional
    public ProjectView updateProgress(Long id, ProgressRequest req) {
        Project p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        if (!p.getDeveloperId().equals(me.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有承接开发者可以更新进度");
        }
        if (p.getStatus() != ProjectStatus.IN_PROGRESS && p.getStatus() != ProjectStatus.REVISION) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "当前状态不可更新进度");
        }
        p.setProgress(req.progress());
        if (req.note() != null && !req.note().isBlank()) {
            p.setMilestoneNote(req.note());
        }
        Project saved = repo.save(p);
        notificationService.notify(saved.getClientId(), NotificationType.PROJECT,
                "项目进度更新：" + saved.getTitle(),
                "当前进度 " + saved.getProgress() + "%。", "/projects/" + saved.getId());
        return view(saved, me);
    }

    // ------------------------------------------------------------------
    // §6.5 提交交付物：IN_PROGRESS / REVISION → DELIVERED，round + 1
    // ------------------------------------------------------------------

    @Transactional
    public ProjectView submitDeliverable(Long id, com.itgig.dto.ProjectDtos.DeliverableRequest req) {
        Project p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        if (!p.getDeveloperId().equals(me.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有承接开发者可以提交交付物");
        }
        assertTransit(p.getStatus(), ProjectStatus.DELIVERED);
        int round = p.getDeliverableRound() + 1;
        p.setDeliverableRound(round);
        p.setStatus(ProjectStatus.DELIVERED);
        p.setDeliveredAt(LocalDateTime.now());
        if (req.note() != null && !req.note().isBlank()) {
            p.setMilestoneNote(req.note());
        }
        Project saved = repo.save(p);

        ProjectDeliverable d = new ProjectDeliverable();
        d.setProject(saved);
        d.setRound(round);
        d.setNote(req.note());
        d.setFileUrls(ViewMapper.join(req.fileUrls()));
        d.setSubmittedBy(me.getUserId());
        d.setStatus(DeliverableStatus.PENDING_ACCEPT);
        deliverableRepo.save(d);

        notificationService.notify(saved.getClientId(), NotificationType.PROJECT,
                "收到第 " + round + " 轮交付：" + saved.getTitle(),
                "请及时验收或要求修改。", "/projects/" + saved.getId());
        return view(saved, me);
    }

    // ------------------------------------------------------------------
    // §5.2 验收放款：DELIVERED → COMPLETED（结算 + 成长值 + 互评提示）
    // ------------------------------------------------------------------

    @Transactional
    public ProjectView accept(Long id, AcceptRequest req) {
        Project p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        if (!p.getClientId().equals(me.getUserId()) && !me.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有客户可以验收");
        }
        Project saved = completeInternal(p, req == null ? null : req.note(), false);
        return view(saved, me);
    }

    /**
     * 超时自动验收（escrow.auto.accept.days，§5.2 托管不可长期冻结）。
     * 交付后超过 N 天客户既未验收也未要求修改/发起纠纷的项目，由系统代客户验收放款，
     * 资金动作与客户主动验收完全等价（同一内部实现），仅通知文案区分。
     * 由 EscrowAutoAcceptJob 定时触发；N 为 0 或负数表示关闭该机制。
     * 定时任务没有安全上下文，因此本链路绝不读取 CurrentUser。
     *
     * @return 本次自动验收的项目数量
     */
    @Transactional
    public int autoAcceptExpired() {
        int days = settingsService.escrowAutoAcceptDays();
        if (days <= 0) {
            return 0;
        }
        List<Project> stale = repo.findByStatusAndDeliveredAtBeforeOrderByIdAsc(
                ProjectStatus.DELIVERED, LocalDateTime.now().minusDays(days));
        for (Project p : stale) {
            completeInternal(p, "客户超过 " + days + " 天未验收，系统自动验收放款", true);
        }
        return stale.size();
    }

    /**
     * 验收放款的统一内部实现：结算 → 交付物归档 → 状态落 COMPLETED → 开发者统计 →
     * 成长值 → 需求完结 → 通知（含双向互评提示）。
     * auto=true 表示超时自动验收（写入 close_reason 式的留痕备注并额外通知客户）。
     */
    private Project completeInternal(Project p, String note, boolean auto) {
        assertTransit(p.getStatus(), ProjectStatus.COMPLETED);
        // 放款：客户解冻托管、开发者入账、平台抽成记账 + 守恒断言（5003）
        walletService.settleOnAccept(p.getClientId(), p.getDeveloperId(),
                p.getEscrowAmount(), p.getDeveloperIncome(), p.getPlatformFee(), p.getId());

        // 当前待验收交付物标记已验收
        deliverableRepo.findByProjectIdOrderByRoundDesc(p.getId()).stream()
                .filter(d -> d.getStatus() == DeliverableStatus.PENDING_ACCEPT)
                .findFirst().ifPresent(d -> {
                    d.setStatus(DeliverableStatus.ACCEPTED);
                    d.setReviewNote(note);
                    d.setReviewedAt(LocalDateTime.now());
                    deliverableRepo.save(d);
                });

        p.setStatus(ProjectStatus.COMPLETED);
        p.setProgress(100);
        p.setCompletedAt(LocalDateTime.now());
        Project saved = repo.save(p);

        // 开发者累计完成数与累计收入（§4.1 completed_projects / total_earned）
        User dev = userRepo.findById(saved.getDeveloperId()).orElseThrow();
        dev.setCompletedProjects(dev.getCompletedProjects() + 1);
        dev.setTotalEarned(WalletService.money(dev.getTotalEarned().add(saved.getDeveloperIncome())));
        userRepo.save(dev);

        // §5.3 结算成长值：50 + min(450, floor(成交金额/100)*5)
        growthService.onProjectSettled(saved.getDeveloperId(), saved.getAgreedPrice());
        requirementService.markCompleted(saved.getRequirementId());

        if (auto) {
            notificationService.notify(saved.getDeveloperId(), NotificationType.PAYMENT,
                    "项目已自动验收放款：" + saved.getTitle(),
                    "客户超时未操作，平台已按规则自动验收，结算收入 "
                            + saved.getDeveloperIncome().toPlainString() + " 资源点已入账。",
                    "/projects/" + saved.getId());
            notificationService.notify(saved.getClientId(), NotificationType.SYSTEM,
                    "项目已自动验收：" + saved.getTitle(),
                    "交付后超过约定时限未验收，系统已确认验收并放款（可联系平台申诉）。",
                    "/projects/" + saved.getId());
        } else {
            notificationService.notify(saved.getDeveloperId(), NotificationType.PAYMENT,
                    "项目已验收放款：" + saved.getTitle(),
                    "结算收入 " + saved.getDeveloperIncome().toPlainString() + " 资源点已入账。",
                    "/projects/" + saved.getId());
        }
        // 双向互评提示（§5.2：完成结算触发互评通知）
        notificationService.notify(saved.getClientId(), NotificationType.REVIEW,
                "项目已完成，快去评价开发者", "完成互评有助于社区信用体系建设。", "/projects/" + saved.getId());
        notificationService.notify(saved.getDeveloperId(), NotificationType.REVIEW,
                "项目已完成，快去评价客户", "完成互评有助于社区信用体系建设。", "/projects/" + saved.getId());
        return saved;
    }

    // ------------------------------------------------------------------
    // §6.5 要求修改：DELIVERED → REVISION
    // ------------------------------------------------------------------

    @Transactional
    public ProjectView requestRevision(Long id, RevisionRequest req) {
        Project p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        if (!p.getClientId().equals(me.getUserId()) && !me.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有客户可以要求修改");
        }
        assertTransit(p.getStatus(), ProjectStatus.REVISION);
        p.setStatus(ProjectStatus.REVISION);
        Project saved = repo.save(p);
        // 最近一轮待验收交付物标记“要求修改”并写入修改意见
        deliverableRepo.findByProjectIdOrderByRoundDesc(p.getId()).stream()
                .filter(d -> d.getStatus() == DeliverableStatus.PENDING_ACCEPT)
                .findFirst().ifPresent(d -> {
                    d.setStatus(DeliverableStatus.REJECTED_REVISION);
                    d.setReviewNote(req.note());
                    d.setReviewedAt(LocalDateTime.now());
                    deliverableRepo.save(d);
                });
        notificationService.notify(saved.getDeveloperId(), NotificationType.PROJECT,
                "客户要求修改：" + saved.getTitle(), req.note(), "/projects/" + saved.getId());
        return view(saved, me);
    }

    // ------------------------------------------------------------------
    // §6.5 取消项目（双方均可发起；已托管则全额退款，platformFee=0，§5.2）
    // ------------------------------------------------------------------

    @Transactional
    public ProjectView cancel(Long id, CancelProjectRequest req) {
        Project p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        requireParty(p, me);
        assertTransit(p.getStatus(), ProjectStatus.CANCELLED);
        // 已托管付款才发生资金动作
        if (walletService.isFunded(p.getId())) {
            walletService.refundEscrow(p.getClientId(), p.getEscrowAmount(), p.getId());
        }
        p.setStatus(ProjectStatus.CANCELLED);
        p.setCancelledAt(LocalDateTime.now());
        p.setCloseReason(req == null || req.reason() == null || req.reason().isBlank()
                ? "项目取消" : req.reason());
        Project saved = repo.save(p);
        requirementService.markCancelled(saved.getRequirementId());
        String content = "项目已取消" + (walletService.frozenAmountOf(saved.getId()).compareTo(BigDecimal.ZERO) == 0
                && saved.getFundedAt() != null ? "，托管资金已全额退回客户。" : "。");
        notificationService.notify(saved.getClientId(), NotificationType.PROJECT,
                "项目已取消：" + saved.getTitle(), content, "/projects/" + saved.getId());
        notificationService.notify(saved.getDeveloperId(), NotificationType.PROJECT,
                "项目已取消：" + saved.getTitle(), content, "/projects/" + saved.getId());
        return view(saved, me);
    }

    // ------------------------------------------------------------------
    // 查询：GET /api/projects/mine / {id} / dashboard
    // ------------------------------------------------------------------

    /** role=client|developer，缺省按用户角色推断（CLIENT 优先） */
    @Transactional(readOnly = true)
    public PageResult<ProjectView> mine(String role, ProjectStatus status, int page, int size) {
        SecurityPrincipal me = CurrentUser.require();
        boolean asDeveloper = "developer".equalsIgnoreCase(role)
                || (role == null || role.isBlank()) && !me.hasRole(Role.CLIENT) && me.hasRole(Role.DEVELOPER);
        Specification<Project> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(asDeveloper ? cb.equal(root.get("developerId"), me.getUserId())
                    : cb.equal(root.get("clientId"), me.getUserId()));
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Project> result = repo.findAll(spec, PageRequest.of(Math.max(page, 0),
                WalletService.clampSize(size), Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, p -> view(p, me));
    }

    /** 详情：双方（或管理员）可见 */
    @Transactional(readOnly = true)
    public ProjectView detail(Long id) {
        Project p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        requireParty(p, me);
        return view(p, me);
    }

    // ------------------------------------------------------------------
    // §6.5 dashboard（12 字段）
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public DashboardView dashboard() {
        SecurityPrincipal me = CurrentUser.require();
        User u = userRepo.findById(me.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        boolean asClient = me.hasRole(Role.CLIENT);
        boolean asDeveloper = me.hasRole(Role.DEVELOPER);

        long requirementCount = 0;
        long openCount = 0;
        if (asClient) {
            List<Requirement> mine = requirementRepo.findByClientId(me.getUserId());
            requirementCount = mine.size();
            openCount = mine.stream().filter(r -> r.getStatus() == RequirementStatus.OPEN).count();
        }
        long bidCount = asDeveloper ? proposalRepo.countByDeveloperId(me.getUserId()) : 0;

        List<ProjectStatus> active = List.of(ProjectStatus.PENDING_FUNDING, ProjectStatus.IN_PROGRESS,
                ProjectStatus.DELIVERED, ProjectStatus.REVISION, ProjectStatus.DISPUTED);
        Specification<Project> mineSpec = (root, query, cb) -> {
            List<Predicate> idConds = new ArrayList<>();
            if (asClient) {
                idConds.add(cb.equal(root.get("clientId"), me.getUserId()));
            }
            if (asDeveloper) {
                idConds.add(cb.equal(root.get("developerId"), me.getUserId()));
            }
            if (idConds.isEmpty()) {
                idConds.add(cb.equal(root.get("clientId"), me.getUserId()));
            }
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.or(idConds.toArray(new Predicate[0])));
            ps.add(cb.equal(root.get("status"), ProjectStatus.COMPLETED));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        long completedProjects = repo.count(mineSpec);
        long activeProjects = 0;
        if (asClient) {
            activeProjects += countActive(me.getUserId(), true, active);
        }
        if (asDeveloper) {
            activeProjects += countActive(me.getUserId(), false, active);
        }

        Wallet w = walletService.getOrCreate(me.getUserId());
        BigDecimal avgRating = asDeveloper ? u.getDevRatingAvg() : u.getClientRatingAvg();
        long unreadMessages = chatMessageRepo.countByIsReadFalseAndSenderIdNot(me.getUserId());
        long unreadNotifications = notificationService.unreadCount(me.getUserId());

        return new DashboardView(
                requirementCount, openCount, bidCount,
                activeProjects, completedProjects,
                WalletService.money(u.getTotalEarned()),
                WalletService.money(w.getTotalExpense()),
                WalletService.money(w.getBalance()),
                WalletService.money(w.getFrozenAmount()),
                avgRating, unreadMessages, unreadNotifications);
    }

    private long countActive(Long userId, boolean asClient, List<ProjectStatus> active) {
        Specification<Project> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get(asClient ? "clientId" : "developerId"), userId),
                root.get("status").in(active));
        return repo.count(spec);
    }

    // ------------------------------------------------------------------
    // ProjectView 组装（actions 布尔计算 + timeline + deliverables + 双向评价）
    // ------------------------------------------------------------------

    public ProjectView view(Project p, SecurityPrincipal me) {
        List<ProjectDeliverable> deliverables = deliverableRepo.findByProjectIdOrderByRoundAsc(p.getId());
        boolean isClient = me != null && p.getClientId().equals(me.getUserId());
        boolean isDeveloper = me != null && p.getDeveloperId().equals(me.getUserId());
        boolean party = isClient || isDeveloper;
        ProjectStatus st = p.getStatus();

        boolean canUpdateOrDeliver = party && isDeveloper
                && (st == ProjectStatus.IN_PROGRESS || st == ProjectStatus.REVISION);
        ProjectActions actions = new ProjectActions(
                isClient && st == ProjectStatus.PENDING_FUNDING,
                canUpdateOrDeliver,
                canUpdateOrDeliver,
                isClient && st == ProjectStatus.DELIVERED,
                isClient && st == ProjectStatus.DELIVERED,
                // DISPUTED 的取消只能走管理员仲裁，双方自助取消排除纠纷态
                party && st != ProjectStatus.DISPUTED && st.canTransitTo(ProjectStatus.CANCELLED),
                party && st.canTransitTo(ProjectStatus.DISPUTED),
                isDeveloper && st == ProjectStatus.COMPLETED
                        && !reviewRepo.existsByProjectIdAndDirection(p.getId(), ReviewDirection.DEVELOPER_TO_CLIENT),
                isClient && st == ProjectStatus.COMPLETED
                        && !reviewRepo.existsByProjectIdAndDirection(p.getId(), ReviewDirection.CLIENT_TO_DEVELOPER));

        Review toClient = reviewRepo.findByProjectIdAndDirection(p.getId(), ReviewDirection.DEVELOPER_TO_CLIENT)
                .orElse(null);
        Review toDeveloper = reviewRepo.findByProjectIdAndDirection(p.getId(), ReviewDirection.CLIENT_TO_DEVELOPER)
                .orElse(null);

        return new ProjectView(
                p.getId(), p.getProjectNo(), p.getRequirementId(), p.getProposalId(), p.getTitle(),
                viewMapper.brief(p.getClient()), viewMapper.brief(p.getDeveloper()),
                WalletService.money(p.getAgreedPrice()), p.getFeeRate(),
                WalletService.money(p.getPlatformFee()), WalletService.money(p.getEscrowAmount()),
                WalletService.money(p.getDeveloperIncome()),
                p.getStatus(), p.getStatus().getLabel(), p.getProgress(), p.getDeliverableRound(),
                p.getMilestoneNote(), p.getFundedAt(), p.getStartedAt(), p.getDeliveredAt(),
                p.getCompletedAt(), p.getCancelledAt(), p.getCloseReason(), p.getCreatedAt(),
                actions,
                deliverables.stream().map(ViewMapper::deliverable).toList(),
                timeline(p, deliverables),
                toClient == null ? null : viewMapper.review(toClient),
                toDeveloper == null ? null : viewMapper.review(toDeveloper));
    }

    /** 时间线：由项目时间戳与交付物轮次组装，按时间升序 */
    private List<TimelineItem> timeline(Project p, List<ProjectDeliverable> deliverables) {
        List<TimelineItem> items = new ArrayList<>();
        items.add(new TimelineItem(p.getCreatedAt(), "选标成交",
                "客户选定开发者，项目创建，等待托管付款"));
        if (p.getFundedAt() != null) {
            items.add(new TimelineItem(p.getFundedAt(), "托管付款",
                    "客户已将 " + p.getEscrowAmount().toPlainString() + " 资源点托管至平台"));
        }
        for (ProjectDeliverable d : deliverables) {
            items.add(new TimelineItem(d.getCreatedAt(), "第 " + d.getRound() + " 轮交付",
                    d.getNote() == null ? "开发者提交了交付物" : d.getNote()));
            if (d.getReviewedAt() != null && d.getStatus() == DeliverableStatus.REJECTED_REVISION) {
                items.add(new TimelineItem(d.getReviewedAt(), "要求修改（第 " + d.getRound() + " 轮）",
                        d.getReviewNote() == null ? "客户提出了修改意见" : d.getReviewNote()));
            }
        }
        if (p.getCompletedAt() != null) {
            // 验收入口有两个（人工 + §12 超时自动），文案不得预设「客户确认」；单位一律资源点（§11.1）
            items.add(new TimelineItem(p.getCompletedAt(), "验收完成",
                    "托管资金已结算给开发者（平台抽成 "
                            + p.getPlatformFee().toPlainString() + " 资源点）"));
        }
        if (p.getCancelledAt() != null) {
            items.add(new TimelineItem(p.getCancelledAt(), "项目取消",
                    p.getCloseReason() == null ? "项目已取消" : p.getCloseReason()));
        }
        items.sort(Comparator.comparing(TimelineItem::time));
        return items;
    }
}
