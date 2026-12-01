package com.itgig.domain.entity;

import com.itgig.domain.enums.DeliverableStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/** SPEC §4.6 project_deliverables（交付物，round 随每次提交递增）。 */
@Entity
@Table(name = "project_deliverables")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class ProjectDeliverable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @Column(name = "project_id", insertable = false, updatable = false)
    private Long projectId;

    @Column(nullable = false)
    private Integer round;

    @Lob
    private String note;

    /** 逗号分隔的文件 URL 列表 */
    @Lob
    @Column(name = "file_urls")
    private String fileUrls;

    @Column(name = "submitted_by")
    private Long submittedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DeliverableStatus status = DeliverableStatus.PENDING_ACCEPT;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 派生只读列镜像赋值，避免新建交付物同事务内 getProjectId() 为 null */
    public void setProject(Project project) {
        this.project = project;
        this.projectId = project == null ? null : project.getId();
    }
}
