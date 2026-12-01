package com.itgig.domain.entity;

import com.itgig.domain.enums.ProposalStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SPEC §4.4 proposals（投标报价）——旧项目完全缺失的核心实体。
 * 唯一约束 (requirement_id, developer_id)：一人一标，可反复编辑直至 SUBMITTED（§5.5）。
 */
@Entity
@Table(name = "proposals", uniqueConstraints =
        @UniqueConstraint(name = "uq_proposals_req_dev", columnNames = {"requirement_id", "developer_id"}))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Proposal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requirement_id")
    private Requirement requirement;

    @Column(name = "requirement_id", insertable = false, updatable = false)
    private Long requirementId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "developer_id")
    private User developer;

    @Column(name = "developer_id", insertable = false, updatable = false)
    private Long developerId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "delivery_days")
    private Integer deliveryDays;

    @Lob
    @Column(name = "cover_letter")
    private String coverLetter;

    @Column(name = "portfolio_url", length = 255)
    private String portfolioUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProposalStatus status = ProposalStatus.SUBMITTED;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // 派生只读列镜像赋值：新建投标 persist 后同事务读取 requirementId/developerId
    // （组装 ProposalView）不至于为 null。
    public void setRequirement(Requirement requirement) {
        this.requirement = requirement;
        this.requirementId = requirement == null ? null : requirement.getId();
    }

    public void setDeveloper(User developer) {
        this.developer = developer;
        this.developerId = developer == null ? null : developer.getId();
    }
}
