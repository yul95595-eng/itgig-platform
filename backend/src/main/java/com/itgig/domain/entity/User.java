package com.itgig.domain.entity;

import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * SPEC §4.1 users。
 * 账号模型见 §2：一个账号可同时拥有 CLIENT 与 DEVELOPER；
 * realnameStatus=VERIFIED 才允许投标；非 ACTIVE 一律拒绝登录与写操作。
 */
@Entity
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(name = "uq_users_username", columnNames = "username"),
        @UniqueConstraint(name = "uq_users_email", columnNames = "email")
})
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String username;

    @Column(nullable = false, length = 100)
    private String email;

    /** BCrypt 哈希，绝不出现在任何 DTO 中 */
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(length = 50)
    private String nickname;

    @Column(name = "avatar_url", length = 255)
    private String avatarUrl;

    @Column(length = 20)
    private String phone;

    @Column(length = 500)
    private String bio;

    @Column(length = 50)
    private String city;

    /** 逗号分隔技能串，DTO 层拆为数组 */
    @Column(length = 500)
    private String skills;

    @Column(name = "years_of_experience")
    private Integer yearsOfExperience;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "realname_status", nullable = false, length = 20)
    private RealnameStatus realnameStatus = RealnameStatus.UNVERIFIED;

    @Column(name = "real_name", length = 50)
    private String realName;

    /** 身份证号仅存掩码，原文不落库 */
    @Column(name = "id_card_no_masked", length = 30)
    private String idCardNoMasked;

    /**
     * 评分口径（全工程统一）：clientRating* = 该用户作为“客户(发包方)”被开发者评价的均分
     * （即 DEVELOPER_TO_CLIENT 方向评价的聚合）；devRating* = 作为“开发者(接单方)”被客户
     * 评价的均分（CLIENT_TO_DEVELOPER 方向聚合）。RequirementView.client 与
     * ProposalView.developer 分别展示对应身份 reputation（SPEC §6.3/§6.4 字段名）。
     */
    @Column(name = "client_rating_avg", nullable = false, precision = 3, scale = 2)
    private BigDecimal clientRatingAvg = BigDecimal.ZERO;

    @Column(name = "client_rating_count", nullable = false)
    private Integer clientRatingCount = 0;

    @Column(name = "dev_rating_avg", nullable = false, precision = 3, scale = 2)
    private BigDecimal devRatingAvg = BigDecimal.ZERO;

    @Column(name = "dev_rating_count", nullable = false)
    private Integer devRatingCount = 0;

    @Column(name = "completed_projects", nullable = false)
    private Integer completedProjects = 0;

    @Column(name = "total_earned", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalEarned = BigDecimal.ZERO;

    /** 签到幂等依据（§5.3：一天仅一次） */
    @Column(name = "last_checkin_date")
    private LocalDate lastCheckinDate;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** 角色记录（§4.2），级联保存，注册时一次事务写入 */
    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<UserRole> roleRecords = new ArrayList<>();

    /** 便捷方法：分配角色（幂等由联合唯一约束兜底） */
    public void assignRole(Role role) {
        boolean exists = roleRecords.stream().anyMatch(r -> r.getRole() == role);
        if (!exists) {
            UserRole ur = new UserRole();
            ur.setUser(this);
            ur.setRole(role);
            roleRecords.add(ur);
        }
    }
}
