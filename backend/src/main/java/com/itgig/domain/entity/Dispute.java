package com.itgig.domain.entity;

import com.itgig.domain.enums.DisputeResolution;
import com.itgig.domain.enums.DisputeStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SPEC §4.11 disputes（纠纷与仲裁）。
 * 仲裁分账必须满足托管守恒：refundAmount + releaseAmount + feeAmount == escrowAmount（§5.2，违反抛 5003）。
 */
@Entity
@Table(name = "disputes")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Dispute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @Column(name = "project_id", insertable = false, updatable = false)
    private Long projectId;

    @Column(name = "initiator_id", nullable = false)
    private Long initiatorId;

    @Column(name = "respondent_id", nullable = false)
    private Long respondentId;

    @Column(nullable = false, length = 100)
    private String reason;

    @Lob
    private String detail;

    @Column(name = "claim_amount", precision = 12, scale = 2)
    private BigDecimal claimAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DisputeStatus status = DisputeStatus.OPEN;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private DisputeResolution resolution;

    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "release_amount", precision = 12, scale = 2)
    private BigDecimal releaseAmount;

    @Column(name = "fee_amount", precision = 12, scale = 2)
    private BigDecimal feeAmount;

    @Column(name = "admin_id")
    private Long adminId;

    @Column(name = "admin_note", length = 500)
    private String adminNote;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 派生只读列镜像赋值，避免新纠纷同事务内 getProjectId() 为 null（组装 DisputeView） */
    public void setProject(Project project) {
        this.project = project;
        this.projectId = project == null ? null : project.getId();
    }
}
