package com.itgig.domain.entity;

import com.itgig.domain.enums.RequirementCategory;
import com.itgig.domain.enums.RequirementStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * SPEC §4.3 requirements（需求/招标）。
 * 状态机见 RequirementStatus.canTransitTo()，Service 只调用不重复写 if。
 */
@Entity
@Table(name = "requirements")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Requirement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id")
    private User client;

    @Column(name = "client_id", insertable = false, updatable = false)
    private Long clientId;

    @Column(nullable = false, length = 100)
    private String title;

    @Lob
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequirementCategory category;

    /** 逗号分隔标签 */
    @Column(name = "skill_tags", length = 255)
    private String skillTags;

    @Column(name = "budget_min", precision = 12, scale = 2)
    private BigDecimal budgetMin;

    @Column(name = "budget_max", precision = 12, scale = 2)
    private BigDecimal budgetMax;

    @Column(name = "expected_days")
    private Integer expectedDays;

    private LocalDate deadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequirementStatus status = RequirementStatus.PENDING_REVIEW;

    @Column(name = "view_count", nullable = false)
    private Integer viewCount = 0;

    @Column(name = "bid_count", nullable = false)
    private Integer bidCount = 0;

    @Column(name = "accepted_proposal_id")
    private Long acceptedProposalId;

    @Column(name = "reject_reason", length = 255)
    private String rejectReason;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * 手动同步派生只读列：@Column(insertable=false) 的 clientId 在新建实体 persist 后
     * 不会被 Hibernate 回写，同一事务内 getClientId() 会读到 null。关联赋值时镜像写入，
     * 保证发布需求后立即用 clientId 发通知、组装视图不会 NPE / 违反 NOT NULL。
     */
    public void setClient(User client) {
        this.client = client;
        this.clientId = client == null ? null : client.getId();
    }
}
