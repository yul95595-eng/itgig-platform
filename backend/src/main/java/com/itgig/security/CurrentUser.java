package com.itgig.security;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.domain.enums.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录用户解析工具（SPEC §6.2：写操作必须从 SecurityPrincipal 取用户）。
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** 未登录 → 2001 UNAUTHORIZED（HTTP 401） */
    public static SecurityPrincipal require() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SecurityPrincipal p)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return p;
    }

    /**
     * 可选主体：公开接口（如需求列表/详情）需要在登录态下计算 canBid/canManage 等
     * 视图字段，但未登录也不应报错，因此返回 null 而非抛 401。
     */
    public static SecurityPrincipal optional() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof SecurityPrincipal p)) {
            return null;
        }
        return p;
    }

    public static Long userId() {
        return require().getUserId();
    }

    /** 角色门槛不足 → 2002 FORBIDDEN（HTTP 403） */
    public static SecurityPrincipal requireRole(Role role) {
        SecurityPrincipal p = require();
        if (!p.hasRole(role)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return p;
    }

    /** 所有权校验：管理员放行，普通用户仅限本人 */
    public static void requireSelfOrAdmin(Long targetUserId) {
        SecurityPrincipal p = require();
        if (!p.isAdmin() && !p.getUserId().equals(targetUserId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }
}
