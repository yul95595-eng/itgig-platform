package com.itgig.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * SPEC §4.14 user_growth（经验等级，独立于 users 以便扩展）。
 * 成长值规则与 6 级阈值见 §5.3 / §5.4，由 GrowthService 维护。
 */
@Entity
@Table(name = "user_growth", uniqueConstraints =
        @UniqueConstraint(name = "uq_growth_user", columnNames = "user_id"))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class UserGrowth {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(name = "growth_value", nullable = false)
    private Integer growthValue = 0;

    @Column(nullable = false)
    private Integer level = 1;

    @Column(name = "completed_count", nullable = false)
    private Integer completedCount = 0;

    @Column(name = "five_star_count", nullable = false)
    private Integer fiveStarCount = 0;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
