package com.itgig.config;

import com.itgig.common.ApiResponse;
import com.itgig.common.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/**
 * Spring Security 6 Lambda 风格配置（SPEC §6.2 公开路径）。
 * 说明：
 * - GET /api/requirements 与 GET /api/requirements/{id} 允许游客浏览；/api/requirements/mine
 *   虽命中同一通配，但控制器内部通过 CurrentUser.require() 强制登录（401），不存在越权。
 * - /api/notifications/stream（SSE，EventSource 无法带 Header）permitAll，
 *   由控制器自行校验 query 参数 token。
 * - /api/admin/** 需 ADMIN。
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final AppProperties props;
    private final ObjectMapper objectMapper;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(props.getCors().getAllowedOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        cfg.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cfg);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // h2-console 需要同源 frame
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                .authorizeHttpRequests(reg -> reg
                        .requestMatchers("/api/auth/login", "/api/auth/register").permitAll()
                        .requestMatchers("/h2-console/**", "/api/h2-console").permitAll()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/swagger-ui/**", "/api/swagger-ui.html", "/api/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/requirements", "/api/requirements/*").permitAll()
                        // SSE：EventSource 不能自定义 Header，改为 query token 由控制器自校验
                        .requestMatchers("/api/notifications/stream").permitAll()
                        .requestMatchers("/api/uploads/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, e) ->
                                writeJson(res, ErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((req, res, e) -> {
                            // 未登录用户触到受限资源时仍按 401 处理，其余 403
                            boolean anonymous = req.getUserPrincipal() == null;
                            writeJson(res, anonymous ? ErrorCode.UNAUTHORIZED : ErrorCode.FORBIDDEN);
                        }))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .httpBasic(b -> b.disable())
                .formLogin(f -> f.disable())
                .logout(l -> l.disable());
        return http.build();
    }

    private void writeJson(HttpServletResponse res, ErrorCode code) throws IOException {
        res.setStatus(code.getHttpStatus());
        res.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(res.getWriter(), ApiResponse.error(code.getCode(), code.getMessage()));
    }
}
