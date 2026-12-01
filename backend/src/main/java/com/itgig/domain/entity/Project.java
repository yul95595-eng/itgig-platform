package com.itgig.domain.entity;

import com.itgig.domain.enums.ProjectStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SPEC §4.5 projects（成交订单）。
 * feeRate 为成交时的抽成率快照（§5.2，含等级折扣），后续平台调参不影响已成交项目。
 * 状态机见 ProjectStatus.canTransitTo()，非法流转抛 5001 → HTTP 409。
 */
@Entity
@Table(name = "projects", uniqueConstraints = {
        @UniqueConstraint(name = "uq_projects_no", columnNames = "project_no"),
        @UniqueConstraint(name = "uq_projects_requirement", columnNames = "requirement_id"),
        @UniqueConstraint(name = "uq_projects_proposal", columnNames = "proposal_id")
})
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_no", nullable = false, length = 32)
    private String projectNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requirement_id")
    private Requirement requirement;

    @Column(name = "requirement_id", insertable = false, updatable = false)
    private Long requirementId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proposal_id")
    private Proposal proposal;

    @Column(name = "proposal_id", insertable = false, updatable = false)
    private Long proposalId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id")
    private User client;

    @Column(name = "client_id", insertable = false, updatable = false)
    private Long clientId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "developer_id")
    private User developer;

    @Column(name = "developer_id", insertable = false, updatable = false)
    private Long developerId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(name = "agreed_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal agreedPrice;

    /** 成交时快照的平台抽成率（4 位小数，已含等级折扣） */
    @Column(name = "fee_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal feeRate;

    @Column(name = "platform_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal platformFee;

    @Column(name = "escrow_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal escrowAmount;

    @Column(name = "developer_income", nullable = false, precision = 12, scale = 2)
    private BigDecimal developerIncome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProjectStatus status = ProjectStatus.PENDING_FUNDING;

    @Column(nullable = false)
    private Integer progress = 0;

    @Column(name = "deliverable_round", nullable = false)
    private Integer deliverableRound = 0;

    @Column(name = "milestone_note", length = 500)
    private String milestoneNote;

    @Column(name = "funded_at")
    private LocalDateTime fundedAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "close_reason", length = 255)
    private String closeReason;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // 派生只读列（insertable=false）在新建实体 persist 后不会被 Hibernate 回写，
    // 关联赋值时镜像写入对应 *Id 字段，避免同一事务内读取到 null（选标建项目后立即
    // 组装 ProjectView / 发通知都依赖这些字段）。
    public void setRequirement(Requirement requirement) {
        this.requirement = requirement;
        this.requirementId = requirement == null ? null : requirement.getId();
    }

    public void setProposal(Proposal proposal) {
        this.proposal = proposal;
        this.proposalId = proposal == null ? null : proposal.getId();
    }

    public void setClient(User client) {
        this.client = client;
        this.clientId = client == null ? null : client.getId();
    }

    public void setDeveloper(User developer) {
        this.developer = developer;
        this.developerId = developer == null ? null : developer.getId();
    }
}
