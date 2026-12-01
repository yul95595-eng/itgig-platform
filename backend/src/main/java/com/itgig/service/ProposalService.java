package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.Project;
import com.itgig.domain.entity.Proposal;
import com.itgig.domain.entity.Requirement;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.NotificationType;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.ProposalStatus;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.RequirementStatus;
import com.itgig.domain.enums.Role;
import com.itgig.dto.ProjectDtos.ProjectView;
import com.itgig.dto.ProposalDtos.CreateProposalRequest;
import com.itgig.dto.ProposalDtos.ProposalView;
import com.itgig.repository.ProjectRepository;
import com.itgig.repository.ProposalRepository;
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
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 投标与选标（SPEC §5.5 / §6.4）。
 * 关键规则（注释即业务规则）：
 * 1. 仅 OPEN 需求可投标（4006）；需求方本人不可自投（4007）；
 *    实名未 VERIFIED 不可投标（2003 REALNAME_REQUIRED，旧项目缺失的门槛）。
 * 2. 一人一标：唯一约束 (requirement_id, developer_id) 兜底；
 *    已有 SUBMITTED 投标 → 覆盖更新（幂等）；已 ACCEPTED/REJECTED → 4005 ALREADY_BID；
 *    已 WITHDRAWN 的投标可重新激活为 SUBMITTED。
 * 3. 客户选标：该标 ACCEPTED，同需求其余 SUBMITTED 标自动 REJECTED，需求 → ASSIGNED，
 *    创建 PENDING_FUNDING 项目并按 §5.2/§5.4 快照抽成率（基础费率 ×（1−等级折扣），4 位小数）。
 * 4. bid_count 以“非撤回投标数”重算写回，保证种子数据与运行时口径一致。
 */
@Service
public class ProposalService {

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final ProposalRepository repo;
    private final ProjectRepository projectRepository;
    private final RequirementService requirementService;
    private final UserService userService;
    private final ViewMapper viewMapper;
    private final NotificationService notificationService;
    private final GrowthService growthService;
    private final PlatformSettingsService settingsService;
    private final ProjectService projectService;

    public ProposalService(ProposalRepository repo,
                           ProjectRepository projectRepository,
                           RequirementService requirementService,
                           UserService userService,
                           ViewMapper viewMapper,
                           NotificationService notificationService,
                           GrowthService growthService,
                           PlatformSettingsService settingsService,
                           ProjectService projectService) {
        this.repo = repo;
        this.projectRepository = projectRepository;
        this.requirementService = requirementService;
        this.userService = userService;
        this.viewMapper = viewMapper;
        this.notificationService = notificationService;
        this.growthService = growthService;
        this.settingsService = settingsService;
        this.projectService = projectService;
    }

    // ------------------------------------------------------------------
    // §6.4 POST /api/requirements/{id}/proposals（投标 / 覆盖更新）
    // ------------------------------------------------------------------

    @Transactional
    public ProposalView bid(Long requirementId, CreateProposalRequest req) {
        SecurityPrincipal me = CurrentUser.requireRole(Role.DEVELOPER);
        User dev = userService.require(me.getUserId());
        if (dev.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.ACCOUNT_NOT_ACTIVE);
        }
        // 实名门槛（SPEC §5.5）：未 VERIFIED 一律拒绝投标 → 2003
        if (dev.getRealnameStatus() != RealnameStatus.VERIFIED) {
            throw new BusinessException(ErrorCode.REALNAME_REQUIRED);
        }
        Requirement r = requirementService.require(requirementId);
        if (r.getStatus() != RequirementStatus.OPEN) {
            throw new BusinessException(ErrorCode.REQUIREMENT_NOT_OPEN);
        }
        if (r.getClientId().equals(me.getUserId())) {
            throw new BusinessException(ErrorCode.SELF_BID_FORBIDDEN);
        }
        Optional<Proposal> existing = repo.findByRequirementIdAndDeveloperId(requirementId, me.getUserId());
        Proposal p;
        if (existing.isPresent()) {
            Proposal e = existing.get();
            if (e.getStatus() == ProposalStatus.SUBMITTED || e.getStatus() == ProposalStatus.WITHDRAWN) {
                // 覆盖更新 / 撤回后重新激活（一人一标的幂等口径）
                p = e;
            } else {
                throw new BusinessException(ErrorCode.ALREADY_BID);
            }
        } else {
            p = new Proposal();
            p.setRequirement(r);
            p.setDeveloper(dev);
        }
        p.setPrice(WalletService.money(req.price()));
        p.setDeliveryDays(req.deliveryDays());
        p.setCoverLetter(req.coverLetter());
        p.setPortfolioUrl(req.portfolioUrl());
        p.setStatus(ProposalStatus.SUBMITTED);
        Proposal saved = repo.save(p);
        // bid_count 以有效投标（非 WITHDRAWN）重算，保证与列表口径自洽
        r.setBidCount((int) repo.countActiveBids(r.getId(), ProposalStatus.WITHDRAWN));
        notificationService.notify(r.getClientId(), NotificationType.PROPOSAL,
                "收到新投标：" + r.getTitle(),
                "开发者 " + dev.getNickname() + " 报价 " + saved.getPrice().toPlainString()
                        + " 资源点，交付周期 " + saved.getDeliveryDays() + " 天。",
                "/requirements/" + r.getId());
        return view(saved);
    }

    // ------------------------------------------------------------------
    // §6.4 PUT /api/proposals/{id}（仅作者、仅 SUBMITTED）
    // ------------------------------------------------------------------

    @Transactional
    public ProposalView update(Long id, CreateProposalRequest req) {
        Proposal p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        if (!p.getDeveloperId().equals(me.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只能修改自己的投标");
        }
        if (p.getStatus() != ProposalStatus.SUBMITTED) {
            throw new BusinessException(ErrorCode.PROPOSAL_ALREADY_DECIDED);
        }
        p.setPrice(WalletService.money(req.price()));
        p.setDeliveryDays(req.deliveryDays());
        p.setCoverLetter(req.coverLetter());
        p.setPortfolioUrl(req.portfolioUrl());
        return view(repo.save(p));
    }

    // ------------------------------------------------------------------
    // §6.4 POST /api/proposals/{id}/accept（需求作者选标 → 成交建项目）
    // ------------------------------------------------------------------

    /**
     * 选标成交（SPEC §5.5 + §5.2 快照）：
     * 目标标 ACCEPTED，其余 SUBMITTED 自动 REJECTED，需求 ASSIGNED，
     * 创建 PENDING_FUNDING 项目；feeRate = 基础抽成率 ×（1 − 开发者等级折扣），4 位小数；
     * platformFee = round(escrow × feeRate, HALF_UP, 2)，developerIncome = escrow − fee。
     */
    @Transactional
    public ProjectView accept(Long id) {
        Proposal p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        Requirement r = p.getRequirement();
        // 仅需求作者可定标（管理员可代操作）
        requirementService.requireOwner(r, me);
        if (p.getStatus() != ProposalStatus.SUBMITTED) {
            throw new BusinessException(ErrorCode.PROPOSAL_ALREADY_DECIDED);
        }
        if (r.getStatus() != RequirementStatus.OPEN) {
            throw new BusinessException(ErrorCode.REQUIREMENT_NOT_OPEN, "需求已成交或已关闭，不可再选标");
        }
        LocalDateTime now = LocalDateTime.now();
        p.setStatus(ProposalStatus.ACCEPTED);
        p.setDecidedAt(now);
        repo.save(p);
        // 同需求其余 SUBMITTED 标自动 REJECTED（§5.5）
        for (Proposal other : repo.findByRequirementIdAndStatus(r.getId(), ProposalStatus.SUBMITTED)) {
            if (!other.getId().equals(p.getId())) {
                other.setStatus(ProposalStatus.REJECTED);
                other.setDecidedAt(now);
                repo.save(other);
                notificationService.notify(other.getDeveloperId(), NotificationType.PROPOSAL,
                        "投标未中选：" + r.getTitle(), "客户已选择其他开发者，本次合作遗憾错过。",
                        "/proposals/" + other.getId());
            }
        }
        requirementService.markAssigned(r.getId(), p.getId());

        // §5.2 / §5.4 抽成率快照（后续平台调参不影响已成交项目）
        int level = growthService.levelOfUser(p.getDeveloperId());
        BigDecimal discount = growthService.feeDiscount(level);
        BigDecimal feeRate = settingsService.feeRate()
                .multiply(BigDecimal.ONE.subtract(discount))
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal escrow = WalletService.money(p.getPrice());
        BigDecimal platformFee = WalletService.money(escrow.multiply(feeRate));
        BigDecimal developerIncome = escrow.subtract(platformFee);

        Project project = new Project();
        project.setProjectNo(nextProjectNo());
        project.setRequirement(r);
        project.setProposal(p);
        project.setClient(r.getClient());
        project.setDeveloper(p.getDeveloper());
        project.setTitle(r.getTitle());
        project.setAgreedPrice(escrow);
        project.setFeeRate(feeRate);
        project.setPlatformFee(platformFee);
        project.setEscrowAmount(escrow);
        project.setDeveloperIncome(developerIncome);
        project.setStatus(ProjectStatus.PENDING_FUNDING);
        Project saved = projectRepository.save(project);

        notificationService.notify(p.getDeveloperId(), NotificationType.PROPOSAL,
                "恭喜中标：" + r.getTitle(),
                "请在客户完成托管付款后开始开发。结算金额 " + developerIncome.toPlainString()
                        + " 资源点（抽成率 " + feeRate.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString() + "%）。",
                "/projects/" + saved.getId());
        notificationService.notify(r.getClientId(), NotificationType.PROPOSAL,
                "已选定开发者：" + r.getTitle(),
                "请完成托管付款以启动项目（金额 " + escrow.toPlainString() + " 资源点）。",
                "/projects/" + saved.getId());
        return projectService.view(saved, me);
    }

    // ------------------------------------------------------------------
    // §6.4 POST /api/proposals/{id}/reject（客户拒绝单个投标，不影响需求状态）
    // ------------------------------------------------------------------

    @Transactional
    public ProposalView reject(Long id, String reason) {
        Proposal p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        requirementService.requireOwner(p.getRequirement(), me);
        if (p.getStatus() != ProposalStatus.SUBMITTED) {
            throw new BusinessException(ErrorCode.PROPOSAL_ALREADY_DECIDED);
        }
        p.setStatus(ProposalStatus.REJECTED);
        p.setDecidedAt(LocalDateTime.now());
        Proposal saved = repo.save(p);
        notificationService.notify(p.getDeveloperId(), NotificationType.PROPOSAL,
                "投标被拒绝：" + p.getRequirement().getTitle(),
                reason == null || reason.isBlank() ? "客户未采纳本次投标。" : reason,
                "/proposals/" + saved.getId());
        return view(saved);
    }

    // ------------------------------------------------------------------
    // §6.4 POST /api/proposals/{id}/withdraw（需求未成交前可撤回）
    // ------------------------------------------------------------------

    @Transactional
    public ProposalView withdraw(Long id) {
        Proposal p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        if (!p.getDeveloperId().equals(me.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只能撤回自己的投标");
        }
        if (p.getStatus() != ProposalStatus.SUBMITTED) {
            throw new BusinessException(ErrorCode.PROPOSAL_ALREADY_DECIDED);
        }
        Requirement r = p.getRequirement();
        // 已成交（存在中选标）则不可撤回
        if (r.getAcceptedProposalId() != null
                || r.getStatus() == RequirementStatus.ASSIGNED
                || r.getStatus() == RequirementStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "需求已选标成交，投标不可撤回");
        }
        p.setStatus(ProposalStatus.WITHDRAWN);
        Proposal saved = repo.save(p);
        r.setBidCount((int) repo.countActiveBids(r.getId(), ProposalStatus.WITHDRAWN));
        return view(saved);
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Proposal require(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "投标不存在: " + id));
    }

    /** GET /api/proposals/{id}：相关方（投标作者 / 需求作者 / 管理员）可见 */
    @Transactional(readOnly = true)
    public ProposalView detail(Long id) {
        Proposal p = require(id);
        SecurityPrincipal me = CurrentUser.require();
        if (!p.getDeveloperId().equals(me.getUserId())
                && !p.getRequirement().getClientId().equals(me.getUserId())
                && !me.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return view(p);
    }

    /** GET /api/requirements/{id}/proposals：仅需求作者（§6.3） */
    @Transactional(readOnly = true)
    public List<ProposalView> forRequirement(Long requirementId) {
        Requirement r = requirementService.require(requirementId);
        SecurityPrincipal me = CurrentUser.require();
        requirementService.requireOwner(r, me);
        return repo.findByRequirementId(requirementId).stream().map(this::view).toList();
    }

    /** GET /api/proposals/mine（DEVELOPER） */
    @Transactional(readOnly = true)
    public PageResult<ProposalView> mine(Long developerId, ProposalStatus status, int page, int size) {
        Specification<Proposal> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("developerId"), developerId));
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Proposal> result = repo.findAll(spec, PageRequest.of(Math.max(page, 0),
                WalletService.clampSize(size), Sort.by(Sort.Direction.DESC, "id")));
        return PageResult.of(result, this::view);
    }

    // ------------------------------------------------------------------
    // 视图与工具
    // ------------------------------------------------------------------

    public ProposalView view(Proposal p) {
        return new ProposalView(
                p.getId(), p.getRequirementId(), p.getRequirement().getTitle(),
                WalletService.money(p.getPrice()), p.getDeliveryDays(), p.getCoverLetter(),
                p.getPortfolioUrl(), p.getStatus(), p.getStatus().getLabel(),
                p.getDecidedAt(), p.getCreatedAt(), viewMapper.brief(p.getDeveloper()));
    }

    /** 项目编号：PRJ + 17 位时间戳 + 3 位随机，长度 ≤32 且唯一性由库约束兜底 */
    private static String nextProjectNo() {
        return "PRJ" + LocalDateTime.now().format(NO_FMT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
