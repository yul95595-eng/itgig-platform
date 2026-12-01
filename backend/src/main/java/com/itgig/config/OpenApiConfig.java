package com.itgig.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** springdoc-openapi：Bearer JWT 安全方案声明。 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI itgigOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("ITGig 智接 · IT众包接单交易平台 API")
                        .version("v2.0")
                        .description("SPEC v2.0 权威契约实现。统一响应 {code,message,data,timestamp}，code=0 成功。"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
