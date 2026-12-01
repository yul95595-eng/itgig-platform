package com.itgig.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * MVC 配置：
 * - /api/uploads/** → 本地上传目录静态映射（SPEC §6.9 文件服务）；
 * - /api/h2-console → forward 到 Boot 固定的 /h2-console
 *   （Spring Boot 3.x 的 H2 控制台 servlet 路径不可定制，SPEC 要求的 /api/h2-console 通过转发实现）。
 */
@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties props;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path dir = Paths.get(props.getUpload().getDir()).toAbsolutePath().normalize();
        registry.addResourceHandler("/api/uploads/**")
                .addResourceLocations("file:" + dir + "/");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/api/h2-console").setViewName("forward:/h2-console");
    }
}
