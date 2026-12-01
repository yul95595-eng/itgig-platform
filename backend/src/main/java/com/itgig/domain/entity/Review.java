package com.itgig.domain.entity;

import com.itgig.domain.enums.ReviewDirection;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * SPEC §4.7 reviews（双向互评）——旧项目缺失。
 * 唯一约束 (project_id, direction)：一个项目每个方向仅一条，重复评价抛 5005。
 */
@Entity
@Table(name = "reviews", uniqueConstraints =
        @UniqueConstraint(name = "uq_reviews_project_direction", columnNames = {"project_id", "direction"}))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @Column(name = "project_id", insertable = false, updatable = false)
    private Long projectId;

    @Column(name = "from_user_id", nullable = false)
    private Long fromUserId;

    @Column(name = "to_user_id", nullable = false)
    private Long toUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReviewDirection direction;

    /** 总分 1..5 */
    @Column(nullable = false)
    private Integer score;

    @Column(length = 255)
    private String tags;

    @Lob
    private String comment;

    @Column(name = "quality_score")
    private Integer qualityScore;

    @Column(name = "speed_score")
    private Integer speedScore;

    @Column(name = "service_score")
    private Integer serviceScore;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 派生只读列镜像赋值，避免新评价同事务内 getProjectId() 为 null（组装 ReviewView） */
    public void setProject(Project project) {
        this.project = project;
        this.projectId = project == null ? null : project.getId();
    }
}
