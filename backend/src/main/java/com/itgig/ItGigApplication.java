package com.itgig;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * ITGig 智接 · IT众包接单交易平台 后端入口。
 * 说明：鉴权完全由 {@code JwtAuthFilter} + SecurityFilterChain 承担，
 * 不提供 UserDetailsService，故排除 {@code UserDetailsServiceAutoConfiguration}，
 * 避免 Spring Boot 生成"随机密码 inMemoryUserDetailsManager"的误导告警。
 * {@code @EnableScheduling} 承载 §5.2 托管超时自动验收（{@code EscrowAutoAcceptJob}），
 * 集成测试通过 {@code app.escrow.scheduling-enabled=false} 关闭该 Bean，避免后台任务干扰用例断言。
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
@EnableScheduling
public class ItGigApplication {

    public static void main(String[] args) {
        SpringApplication.run(ItGigApplication.class, args);
    }
}
