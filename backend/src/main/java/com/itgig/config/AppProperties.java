package com.itgig.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** app.* 自定义配置项（见 application.yml）。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Upload upload = new Upload();
    private Cors cors = new Cors();
    private Escrow escrow = new Escrow();

    @Getter
    @Setter
    public static class Jwt {
        /** HS256 密钥，dev 明示（SPEC §6.2），要求至少 32 字节 */
        private String secret = "itgig-dev-jwt-secret-key-must-be-at-least-32-bytes!";
        /** 有效期（天），SPEC 要求 7 天 */
        private long expireDays = 7;
    }

    @Getter
    @Setter
    public static class Upload {
        /** 上传文件存放目录 */
        private String dir = "./uploads";
    }

    @Getter
    @Setter
    public static class Cors {
        /** 允许的前端来源 */
        private List<String> allowedOrigins = List.of("http://localhost:5173");
    }

    /**
     * §5.2 托管超时自动验收（SPEC AMENDMENT v2.2 补齐的执行器开关）。
     * 天数阈值本身存在 platform_settings（escrow.auto.accept.days，可由管理端调整），
     * 此处只配置「什么时候扫、要不要扫」，避免把调度周期当成业务参数塞进数据库。
     */
    @Getter
    @Setter
    public static class Escrow {
        /** 是否启用定时扫描（集成测试置 false，防止后台任务与用例断言竞争） */
        private boolean schedulingEnabled = true;
        /** 每天 03:15 扫描：避开 03:00 的日统计类任务 */
        private String autoAcceptCron = "0 15 3 * * *";
    }
}
