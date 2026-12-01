package com.itgig.config;

import com.itgig.common.BusinessException;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.entity.User;
import com.itgig.repository.UserRepository;
import com.itgig.repository.UserRoleRepository;
import com.itgig.security.JwtService;
import com.itgig.security.SecurityPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 真实 JWT 认证过滤器（修正旧项目“token 生成了但没人验”的最严重缺陷）。
 * 解析 Authorization: Bearer → 验签 → 查库校验账号状态 ACTIVE → 写入 SecurityContext。
 * 解析失败不在此处直接 401，交给 SecurityConfig 的 EntryPoint / 全局异常处理。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            try {
                SecurityPrincipal parsed = jwtService.parse(token);
                User user = userRepository.findById(parsed.getUserId()).orElse(null);
                // 登录凭证有效但账号被冻结/封禁 → 不注入认证信息（§2：非 ACTIVE 拒绝写操作）
                if (user != null && user.getAccountStatus() == AccountStatus.ACTIVE) {
                    // 角色以库内为准（token 签发后被撤角色应立即生效）
                    var roles = userRoleRepository.findByUserId(user.getId()).stream()
                            .map(r -> r.getRole())
                            .toList();
                    List<SimpleGrantedAuthority> authorities = roles.stream()
                            .map(r -> new SimpleGrantedAuthority("ROLE_" + r.name()))
                            .toList();
                    SecurityPrincipal principal = new SecurityPrincipal(user.getId(), user.getUsername(), roles);
                    UsernamePasswordAuthenticationToken auth =
                            new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (BusinessException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
