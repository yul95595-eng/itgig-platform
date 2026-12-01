package com.itgig.security;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.config.AppProperties;
import com.itgig.domain.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * JWT 生成与解析（jjwt 0.12.x，HS256）。
 * Claims：sub=userId、username、roles（SPEC §6.2）。
 */
@Service
public class JwtService {

    private final AppProperties props;
    private final SecretKey key;

    public JwtService(AppProperties props) {
        this.props = props;
        byte[] secretBytes = props.getJwt().getSecret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret 至少需要 32 字节（HS256）");
        }
        this.key = Keys.hmacShaKeyFor(secretBytes);
    }

    public long expiresInSeconds() {
        return Duration.ofDays(props.getJwt().getExpireDays()).toSeconds();
    }

    public String generateToken(Long userId, String username, List<Role> roles) {
        Instant now = Instant.now();
        Instant exp = now.plus(Duration.ofDays(props.getJwt().getExpireDays()));
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("roles", roles.stream().map(Enum::name).toList())
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析并验签；无效/过期 → 2001 UNAUTHORIZED。
     */
    public SecurityPrincipal parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            Long userId = Long.valueOf(claims.getSubject());
            String username = claims.get("username", String.class);
            List<String> raw = claims.get("roles", List.class);
            List<Role> roles = (raw == null ? List.<String>of() : raw).stream()
                    .map(Role::valueOf)
                    .toList();
            return new SecurityPrincipal(userId, username, roles);
        } catch (JwtException | IllegalArgumentException | ClassCastException e) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录凭证无效或已过期");
        }
    }
}
