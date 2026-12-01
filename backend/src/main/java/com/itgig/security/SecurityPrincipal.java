package com.itgig.security;

import com.itgig.domain.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.io.Serializable;
import java.util.List;

/**
 * 认证主体（SPEC §6.2）。
 * 服务层与控制器只能从这里取当前用户身份——严禁把路径/Body 中的 userId 当身份来源（旧项目全面越权根因）。
 */
@Getter
@AllArgsConstructor
public class SecurityPrincipal implements Serializable {

    private final Long userId;
    private final String username;
    private final List<Role> roles;

    public boolean hasRole(Role role) {
        return roles != null && roles.contains(role);
    }

    public boolean isAdmin() {
        return hasRole(Role.ADMIN);
    }
}
