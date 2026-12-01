package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.Requirement;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.NotificationType;
import com.itgig.domain.enums.RequirementStatus;
import com.itgig.domain.enums.Role;
import com.itgig.dto.RequirementDtos.CancelRequest;
import com.itgig.dto.RequirementDtos.PublishRequirementRequest;
import com.itgig.dto.RequirementDtos.RequirementView;
import com.itgig.dto.RequirementDtos.UpdateRequirementRequest;
import com.itgig.repository.RequirementRepository;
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
import java.util.List;

/**
 * 需求（招标）服务（SPEC §5.1 需求状态机 / §6.3）。
 * 状态流转一律调用 RequirementStatus.canTransitTo()，Service 不重复写 if。
 */
@Service
public class RequirementService {

    private final RequirementRepository repo;
    private final UserService userService;
    private final ViewMapper viewMapper;
    private final NotificationService notificationService;
    private final PlatformSettingsService settingsService;

    public RequirementService(RequirementRepository repo,
                              UserService userService,
                              ViewMapper viewMapper,
                              NotificationService notificationService,
                              PlatformSettingsService settingsService) {
        this.repo = repo;
        this.userService = userService;
        this.viewMapper = viewMapper;
        this.notificationService = notificationService;
        this.settingsService = settingsService;
    }

    /** 状态机守卫：非法流转 → 5001（HTTP 409） */
    public static void assertTransit(RequirementStatus from, RequirementStatus to) {
        if (!from.canTransitTo(to)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "需求状态不允许从 " + from.getLabel() + " 流转到 " + to.getLabel());
        }
    }

    // ------------------------------------------------------------------
    // 发布 / 编辑 / 撤回
    // ------------------------------------------------------------------

    /**
     * 发布需求：受 platform.requirement.autoReview 开关控制，
     * 开启 → 直接 OPEN（记 publishedAt），关闭 → PENDING_REVIEW 等管理员审核。
     */
    @Transactional
    public RequirementView publish(PublishRequirementRequest req) {
        SecurityPrincipal me = CurrentUser.requireRole(Role.CLIENT);
        if (req.budgetMin() != null && req.budgetMax() != null
                && req.budgetMax().compareTo(req.budgetMin()) < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "预算上限不得小于下限");
        }
        Requirement r = new Requirement();
        r.setClient(userService.require(me.getUserId()));
        r.setTitle(req.title().trim());
        r.setDescription(req.description());
        r.setCategory(req.category());
        r.setSkillTags(ViewMapper.join(req.skillTags()));
        r.setBudgetMin(req.budgetMin());
        r.setBudgetMax(req.budgetMax());
        r.setExpectedDays(req.expectedDays());
        r.setDeadline(req.deadline());
        boolean auto = settingsService.autoReview();
        r.setStatus(auto ? RequirementStatus.OPEN : RequirementStatus.PENDING_REVIEW);
        if (auto) {
            r.setPublishedAt(LocalDateTime.now());
        }
        Requirement saved = repo.save(r);
        notificationService.notify(saved.getClientId(), NotificationType.REQUIREMENT,
                "需求已发布：" + saved.getTitle(),
                auto ? "需求已通过自动审核进入招标大厅，可接收投标。" : "需求已提交，等待平台审核。",
                "/requirements/" + saved.getId());
        return view(saved, me);
    }

    /** 编辑：仅作者本人，且状态为 PENDING_REVIEW / OPEN */
    @Transactional
    public RequirementView update(Long id, UpdateRequirementRequest req) {
        Requirement r = require(id);
        SecurityPrincipal me = CurrentUser.require();
        requireOwner(r, me);
        if (r.getStatus() != RequirementStatus.PENDING_REVIEW && r.getStatus() != RequirementStatus.OPEN) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "当前状态不可编辑需求");
        }
        if (req.title() != null && !req.title().isBlank()) {
            r.setTitle(req.title().trim());
        }
        if (req.description() != null && !req.description().isBlank()) {
            r.setDescription(req.description());
        }
        if (req.category() != null) {
            r.setCategory(req.category());
        }
        if (req.skillTags() != null) {
            r.setSkillTags(ViewMapper.join(req.skillTags()));
        }
        if (req.budgetMin() != null) {
            r.setBudgetMin(req.budgetMin());
        }
        if (req.budgetMax() != null) {
            r.setBudgetMax(req.budgetMax());
        }
        if (r.getBudgetMin() != null && r.getBudgetMax() != null
                && r.getBudgetMax().compareTo(r.getBudgetMin()) < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "预算上限不得小于下限");
        }
        if (req.expectedDays() != null) {
            r.setExpectedDays(req.expectedDays());
        }
        if (req.deadline() != null) {
            r.setDeadline(req.deadline());
        }
        return view(repo.save(r), me);
    }

    /** 客户撤回：OPEN → CANCELLED */
    @Transactional
    public RequirementView cancel(Long id, CancelRequest req) {
        Requirement r = require(id);
        SecurityPrincipal me = CurrentUser.require();
        requireOwner(r, me);
        assertTransit(r.getStatus(), RequirementStatus.CANCELLED);
        r.setStatus(RequirementStatus.CANCELLED);
        r.setClosedAt(LocalDateTime.now());
        return view(repo.save(r), me);
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Requirement require(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "需求不存在: " + id));
    }

    /**
     * 公开列表（SPEC §6.3）：游客仅可见 OPEN / COMPLETED；
     * 登录客户额外可见自己发布的全部状态需求；管理员可见全部。
     */
    @Transactional(readOnly = true)
    public PageResult<RequirementView> page(RequirementStatus status, String category, String q,
                                            String skillTag, BigDecimal budgetMin, BigDecimal budgetMax,
                                            String sort, int page, int size) {
        SecurityPrincipal me = CurrentUser.optional();
        boolean admin = me != null && me.isAdmin();
        Specification<Requirement> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            } else if (!admin) {
                List<RequirementStatus> visible = List.of(RequirementStatus.OPEN, RequirementStatus.COMPLETED);
                List<Predicate> vis = new ArrayList<>();
                vis.add(root.get("status").in(visible));
                if (me != null && me.hasRole(Role.CLIENT)) {
                    vis.add(cb.equal(root.get("clientId"), me.getUserId()));
                }
                ps.add(cb.or(vis.toArray(new Predicate[0])));
            }
            if (category != null && !category.isBlank()) {
                ps.add(cb.equal(root.get("category"),
                        com.itgig.domain.enums.RequirementCategory.valueOf(category.toUpperCase())));
            }
            if (skillTag != null && !skillTag.isBlank()) {
                ps.add(cb.like(root.get("skillTags"), "%" + skillTag.trim() + "%"));
            }
            if (q != null && !q.isBlank()) {
                String kw = "%" + q.trim() + "%";
                ps.add(cb.or(cb.like(root.get("title"), kw), cb.like(root.get("description"), kw)));
            }
            if (budgetMin != null) {
                ps.add(cb.greaterThanOrEqualTo(root.get("budgetMax"), budgetMin));
            }
            if (budgetMax != null) {
                ps.add(cb.lessThanOrEqualTo(root.get("budgetMin"), budgetMax));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Requirement> result = repo.findAll(spec, PageRequest.of(Math.max(page, 0),
                WalletService.clampSize(size), sortOf(sort)));
        return PageResult.of(result, r -> view(r, me));
    }

    private static Sort sortOf(String sort) {
        String s = sort == null ? "latest" : sort;
        return switch (s) {
            case "budgetDesc" -> Sort.by(Sort.Direction.DESC, "budgetMax");
            case "budgetAsc" -> Sort.by(Sort.Direction.ASC, "budgetMin");
            case "mostBid" -> Sort.by(Sort.Direction.DESC, "bidCount");
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
    }

    /** 详情：view_count 自增（SPEC §6.3） */
    @Transactional
    public RequirementView detail(Long id) {
        Requirement r = require(id);
        r.setViewCount(r.getViewCount() + 1);
        repo.save(r);
        return view(r, CurrentUser.optional());
    }

    /** 我的需求（CLIENT） */
    @Transactional(readOnly = true)
    public PageResult<RequirementView> mine(Long clientId, RequirementStatus status, int page, int size) {
        Specification<Requirement> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("clientId"), clientId));
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Requirement> result = repo.findAll(spec, PageRequest.of(Math.max(page, 0),
                WalletService.clampSize(size), Sort.by(Sort.Direction.DESC, "id")));
        SecurityPrincipal me = CurrentUser.optional();
        return PageResult.of(result, r -> view(r, me));
    }

    /** 作者本人的投标列表查询用（越权 → 403） */
    public void requireOwner(Requirement r, SecurityPrincipal me) {
        if (!me.isAdmin() && !r.getClientId().equals(me.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有需求发布者可以操作该需求");
        }
    }

    // ------------------------------------------------------------------
    // 平台审核与跨服务状态推进
    // ------------------------------------------------------------------

    @Transactional
    public Requirement approve(Long id) {
        Requirement r = require(id);
        assertTransit(r.getStatus(), RequirementStatus.OPEN);
        r.setStatus(RequirementStatus.OPEN);
        r.setPublishedAt(LocalDateTime.now());
        r.setRejectReason(null);
        Requirement saved = repo.save(r);
        notificationService.notify(saved.getClientId(), NotificationType.REQUIREMENT,
                "需求审核通过：" + saved.getTitle(), "需求已进入招标大厅。", "/requirements/" + saved.getId());
        return saved;
    }

    @Transactional
    public Requirement reject(Long id, String reason) {
        Requirement r = require(id);
        assertTransit(r.getStatus(), RequirementStatus.REJECTED);
        r.setStatus(RequirementStatus.REJECTED);
        r.setRejectReason(reason);
        r.setClosedAt(LocalDateTime.now());
        Requirement saved = repo.save(r);
        notificationService.notify(saved.getClientId(), NotificationType.REQUIREMENT,
                "需求审核未通过：" + saved.getTitle(), reason == null ? "请修改后重新提交。" : reason,
                "/me/requirements");
        return saved;
    }

    /** 选标成交后推进需求状态（供 ProposalService 调用）：OPEN → ASSIGNED */
    @Transactional
    public Requirement markAssigned(Long id, Long acceptedProposalId) {
        Requirement r = require(id);
        assertTransit(r.getStatus(), RequirementStatus.ASSIGNED);
        r.setStatus(RequirementStatus.ASSIGNED);
        r.setAcceptedProposalId(acceptedProposalId);
        return repo.save(r);
    }

    /** 项目完成后推进需求状态：ASSIGNED → COMPLETED */
    @Transactional
    public void markCompleted(Long id) {
        Requirement r = require(id);
        if (r.getStatus().canTransitTo(RequirementStatus.COMPLETED)) {
            r.setStatus(RequirementStatus.COMPLETED);
            r.setClosedAt(LocalDateTime.now());
            repo.save(r);
        }
    }

    /** 项目取消后推进需求状态：ASSIGNED → CANCELLED */
    @Transactional
    public void markCancelled(Long id) {
        Requirement r = require(id);
        if (r.getStatus().canTransitTo(RequirementStatus.CANCELLED)) {
            r.setStatus(RequirementStatus.CANCELLED);
            r.setClosedAt(LocalDateTime.now());
            repo.save(r);
        }
    }

    /** 投标数 +1（供 ProposalService 调用） */
    @Transactional
    public void incrementBidCount(Long id) {
        Requirement r = require(id);
        r.setBidCount(r.getBidCount() + 1);
        repo.save(r);
    }

    // ------------------------------------------------------------------
    // 视图
    // ------------------------------------------------------------------

    /** 组装 RequirementView：canBid / canManage 依据当前登录主体计算 */
    public RequirementView view(Requirement r, SecurityPrincipal me) {
        User client = r.getClient();
        boolean canBid = false;
        boolean canManage = false;
        if (me != null) {
            canManage = me.isAdmin() || r.getClientId().equals(me.getUserId());
            canBid = r.getStatus() == RequirementStatus.OPEN
                    && !r.getClientId().equals(me.getUserId())
                    && me.hasRole(Role.DEVELOPER);
        }
        return new RequirementView(
                r.getId(), r.getTitle(), r.getDescription(), r.getCategory(), r.getCategory().getLabel(),
                com.itgig.dto.UserDtos.splitSkills(r.getSkillTags()), r.getBudgetMin(), r.getBudgetMax(),
                r.getExpectedDays(), r.getDeadline(), r.getStatus(), r.getStatus().getLabel(),
                r.getViewCount(), r.getBidCount(), r.getAcceptedProposalId(),
                r.getCreatedAt(), r.getPublishedAt(), viewMapper.brief(client),
                canBid, canManage,
                r.getStatus() == RequirementStatus.REJECTED ? r.getRejectReason() : null);
    }
}
