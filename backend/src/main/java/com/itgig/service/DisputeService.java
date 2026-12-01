package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.domain.entity.Dispute;
import com.itgig.domain.entity.Project;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.DisputeResolution;
import com.itgig.domain.enums.DisputeStatus;
import com.itgig.domain.enums.NotificationType;
import com.itgig.domain.enums.ProjectStatus;
import com.itgig.domain.enums.Role;
import com.itgig.dto.ProjectDtos;
import com.itgig.dto.WalletDtos;
import com.itgig.repository.DisputeRepository;
import com.itgig.repository.ProjectRepository;
import com.itgig.repository.UserRepository;
import com.itgig.security.SecurityPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * SPEC §5.1 / §5.2 纠纷与仲裁。
 * 关键业务规则（中文注释说明）：
 * 1) 仅项目双方可发起纠纷；进行中的项目（IN_PROGRESS/DELIVERED/REVISION）→ DISPUTED
 *    必须通过状态机守卫，非法流转抛 5001（409）；
 * 2) 同一项目同时只允许一条 OPEN 纠纷；
 * 3) 仲裁裁决由管理员执行（端点在 /api/admin/**，由 SecurityConfig 保证 ADMIN 角色）：
 *    REFUND_FULL → 全额退客户；RELEASE_FULL → 全额放款开发者；
 *    REFUND_PARTIAL / RELEASE_PARTIAL → 按请求金额分账，余额自动作为平台手续费扣除；
 *    资金守恒（refund + release + fee == 托管额）由 WalletService.arbitrate 内部断言，
 *    违反抛 5003；
 * 4) 裁决后项目状态：有放款 → COMPLETED（并联动需求 COMPLETED）；
 *    零放款（含全额退款）→ CANCELLED（联动需求 CANCELLED）。
 */
@Service
public class DisputeService {

    private final DisputeRepository disputeRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectService projectService;
    private final WalletService walletService;
    private final RequirementService requirementService;
    private final NotificationService notificationService;
    private final ViewMapper viewMapper;

    public DisputeService(DisputeRepository disputeRepository,
                          ProjectRepository projectRepository,
                          UserRepository userRepository,
                          ProjectService projectService,
                          WalletService walletService,
                          RequirementService requirementService,
                          NotificationService notificationService,
                          ViewMapper viewMapper) {
        this.disputeRepository = disputeRepository;
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.projectService = projectService;
        this.walletService = walletService;
        this.requirementService = requirementService;
        this.notificationService = notificationService;
        this.viewMapper = viewMapper;
    }

    /** 发起纠纷：POST /api/projects/{id}/disputes */
    @Transactional
    public ProjectDtos.DisputeView create(Long projectId, ProjectDtos.CreateDisputeRequest req,
                                          SecurityPrincipal me) {
        Project p = projectService.require(projectId);
        Long respondentId;
        if (p.getClientId().equals(me.getUserId())) {
            respondentId = p.getDeveloperId();
        } else if (p.getDeveloperId().equals(me.getUserId())) {
            respondentId = p.getClientId();
        } else {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有项目双方可以发起纠纷");
        }
        if (p.getStatus() == ProjectStatus.DISPUTED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "该项目已处于纠纷仲裁中");
        }
        if (disputeRepository.findFirstByProjectIdAndStatusOrderByIdDesc(p.getId(), DisputeStatus.OPEN)
                .isPresent()) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "该项目已有待仲裁的纠纷");
        }
        ProjectService.assertTransit(p.getStatus(), ProjectStatus.DISPUTED);

        p.setStatus(ProjectStatus.DISPUTED);
        projectRepository.save(p);

        Dispute d = new Dispute();
        d.setProject(p);
        d.setInitiatorId(me.getUserId());
        d.setRespondentId(respondentId);
        d.setReason(req.reason());
        d.setDetail(req.detail());
        d.setClaimAmount(scale2(req.claimAmount()));
        d.setStatus(DisputeStatus.OPEN);
        Dispute saved = disputeRepository.save(d);

        String initiatorName = viewMapper.brief(me.getUserId()).nickname();
        notificationService.notify(respondentId, NotificationType.PROJECT,
                "项目纠纷已进入平台仲裁",
                initiatorName + " 就项目《" + p.getTitle() + "》发起了纠纷，平台将介入仲裁。",
                "/projects/" + p.getId());
        notifyAdmins("新的纠纷待仲裁",
                "项目《" + p.getTitle() + "》（" + p.getProjectNo() + "）发起了纠纷仲裁，请及时处理。",
                "/admin/disputes");
        return view(saved);
    }

    /**
     * 仲裁裁决（管理员）：POST /api/admin/disputes/{id}/resolve。
     * adminId 一律来自 SecurityPrincipal，不接受请求体传入。
     */
    @Transactional
    public ProjectDtos.DisputeView resolve(Long disputeId, WalletDtos.ResolveDisputeRequest req, Long adminId) {
        Dispute d = disputeRepository.findById(disputeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "纠纷不存在"));
        if (d.getStatus() != DisputeStatus.OPEN) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "该纠纷已裁决，不可重复处理");
        }
        Project p = projectService.require(d.getProjectId());
        if (p.getStatus() != ProjectStatus.DISPUTED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "项目当前状态不是纠纷中");
        }
        DisputeResolution resolution;
        try {
            resolution = DisputeResolution.valueOf(req.resolution().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "无效的裁决类型: " + req.resolution());
        }
        BigDecimal escrow = p.getEscrowAmount() == null ? BigDecimal.ZERO : scale2(p.getEscrowAmount());
        BigDecimal refund;
        BigDecimal release;
        switch (resolution) {
            case REFUND_FULL -> {
                refund = escrow;
                release = BigDecimal.ZERO;
            }
            case RELEASE_FULL -> {
                refund = BigDecimal.ZERO;
                release = escrow;
            }
            case REFUND_PARTIAL, RELEASE_PARTIAL -> {
                refund = req.refundAmount() == null ? BigDecimal.ZERO : scale2(req.refundAmount());
                release = req.releaseAmount() == null ? BigDecimal.ZERO : scale2(req.releaseAmount());
                if (refund.compareTo(BigDecimal.ZERO) <= 0 && release.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "部分裁决必须指定退款或放款金额");
                }
                if (refund.add(release).compareTo(escrow) > 0) {
                    throw new BusinessException(ErrorCode.ESCROW_IMBALANCE,
                            "退款 + 放款不得超过托管金额 " + escrow.toPlainString());
                }
            }
            default -> throw new BusinessException(ErrorCode.BAD_REQUEST, "无效的裁决类型");
        }

        // 资金分账 + 守恒断言（5003 由 WalletService 内部完成）
        walletService.arbitrate(p.getClientId(), p.getDeveloperId(), escrow, refund, release, p.getId());
        BigDecimal fee = escrow.subtract(refund).subtract(release);

        d.setResolution(resolution);
        d.setRefundAmount(refund);
        d.setReleaseAmount(release);
        d.setFeeAmount(fee);
        d.setStatus(DisputeStatus.RESOLVED);
        d.setAdminId(adminId);
        d.setAdminNote(req.note());
        d.setResolvedAt(LocalDateTime.now());
        disputeRepository.save(d);

        LocalDateTime now = LocalDateTime.now();
        if (release.compareTo(BigDecimal.ZERO) > 0) {
            // 有放款视为成交完结：DISPUTED → COMPLETED
            ProjectService.assertTransit(p.getStatus(), ProjectStatus.COMPLETED);
            p.setStatus(ProjectStatus.COMPLETED);
            p.setCompletedAt(now);
            projectRepository.save(p);
            requirementService.markCompleted(p.getRequirementId());
        } else {
            // 零放款（含全额退款）：DISPUTED → CANCELLED
            ProjectService.assertTransit(p.getStatus(), ProjectStatus.CANCELLED);
            p.setStatus(ProjectStatus.CANCELLED);
            p.setCancelledAt(now);
            p.setCloseReason("仲裁裁决退款：" + resolution.getLabel());
            projectRepository.save(p);
            requirementService.markCancelled(p.getRequirementId());
        }

        // AMENDMENT v2：资金语义统一为资源点，通知文案不得再出现「元」
        String resultText = resolution.getLabel() + "，退款 " + refund.toPlainString()
                + " 资源点，放款 " + release.toPlainString() + " 资源点，平台手续费 "
                + fee.toPlainString() + " 资源点。";
        notificationService.notify(d.getInitiatorId(), NotificationType.ADMIN,
                "纠纷仲裁结果：" + p.getTitle(), resultText, "/projects/" + p.getId());
        notificationService.notify(d.getRespondentId(), NotificationType.ADMIN,
                "纠纷仲裁结果：" + p.getTitle(), resultText, "/projects/" + p.getId());
        return view(d);
    }

    /**
     * 纠纷分页（§6.10 GET /api/admin/disputes?status&page&size）：id 倒序。
     */
    @Transactional(readOnly = true)
    public com.itgig.common.PageResult<ProjectDtos.DisputeView> page(DisputeStatus status, int page, int size) {
        org.springframework.data.jpa.domain.Specification<Dispute> spec = (root, query, cb) ->
                status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
        org.springframework.data.domain.Page<Dispute> result = disputeRepository.findAll(spec,
                org.springframework.data.domain.PageRequest.of(Math.max(page, 0),
                        Math.min(Math.max(size, 1), 100),
                        org.springframework.data.domain.Sort.Direction.DESC, "id"));
        return com.itgig.common.PageResult.of(result, this::view);
    }

    /** 纠纷列表（可按状态过滤），倒序 */
    @Transactional(readOnly = true)
    public List<ProjectDtos.DisputeView> list(DisputeStatus status) {
        List<Dispute> all = status == null
                ? disputeRepository.findAll(org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Direction.DESC, "id"))
                : disputeRepository.findAll((org.springframework.data.jpa.domain.Specification<Dispute>)
                        (root, query, cb) -> cb.equal(root.get("status"), status),
                        org.springframework.data.domain.Sort.by(
                                org.springframework.data.domain.Sort.Direction.DESC, "id"));
        List<ProjectDtos.DisputeView> out = new ArrayList<>();
        for (Dispute d : all) {
            out.add(view(d));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public ProjectDtos.DisputeView detail(Long id) {
        return view(disputeRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "纠纷不存在")));
    }

    /** 通知全部管理员（管理员数量极少，内存过滤 roleRecords 可接受） */
    private void notifyAdmins(String title, String content, String link) {
        for (User u : userRepository.findAll()) {
            if (u.getRoleRecords() != null && u.getRoleRecords().stream()
                    .anyMatch(r -> r.getRole() == Role.ADMIN)) {
                notificationService.notify(u.getId(), NotificationType.ADMIN, title, content, link);
            }
        }
    }

    private ProjectDtos.DisputeView view(Dispute d) {
        Project p = d.getProject();
        return new ProjectDtos.DisputeView(
                d.getId(),
                d.getProjectId(),
                p.getProjectNo(),
                d.getInitiatorId(),
                viewMapper.brief(d.getInitiatorId()).nickname(),
                d.getRespondentId(),
                viewMapper.brief(d.getRespondentId()).nickname(),
                d.getReason(),
                d.getDetail(),
                scale2(d.getClaimAmount()),
                d.getStatus().name(),
                d.getStatus().getLabel(),
                d.getResolution() == null ? null : d.getResolution().name(),
                scale2(d.getRefundAmount()),
                scale2(d.getReleaseAmount()),
                scale2(d.getFeeAmount()),
                d.getAdminNote(),
                d.getCreatedAt(),
                d.getResolvedAt());
    }

    private static BigDecimal scale2(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }
}
