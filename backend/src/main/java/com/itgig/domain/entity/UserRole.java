package com.itgig.domain.entity;

import com.itgig.domain.enums.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** SPEC §4.2 user_roles：(user_id, role) 联合唯一。 */
@Entity
@Table(name = "user_roles", uniqueConstraints =
        @UniqueConstraint(name = "uq_user_roles", columnNames = {"user_id", "role"}))
@Getter
@Setter
public class UserRole {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "user_id", insertable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /** 派生只读列镜像赋值（注意：级联保存前 user 尚未落库时 id 为空属正常，flush 后不再读取） */
    public void setUser(User user) {
        this.user = user;
        this.userId = user == null ? null : user.getId();
    }
}
