package com.itgig.task;

import com.itgig.service.ProjectService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * SPEC §5.2 托管超时自动验收执行器（AMENDMENT v2.2 补齐）。
 *
 * 业务动机：客户托管付款后若长期不验收，资源点会一直冻结在平台账上，
 * 既占用客户资金、又让开发者收入无法结算。平台参数 escrow.auto.accept.days
 * 定义了「交付后 N 天视为默认验收」，本 Job 就是该参数的执行器。
 *
 * 关闭方式（两种，语义不同）：
 * 1. app.escrow.scheduling-enabled=false → 整个 Job 不注册（集成测试用，杜绝并发干扰）；
 * 2. escrow.auto.accept.days<=0 → Job 仍按时触发，但 ProjectService.autoAcceptExpired() 直接返回 0
 *    （管理端可通过平台参数关闭自动验收，保留人工验收流程）。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.escrow", name = "scheduling-enabled",
        havingValue = "true", matchIfMissing = true)
public class EscrowAutoAcceptJob {

    private final ProjectService projectService;

    public EscrowAutoAcceptJob(ProjectService projectService) {
        this.projectService = projectService;
    }

    /** 默认每天 03:15 扫描（cron 可用 app.escrow.auto-accept-cron 覆盖） */
    @Scheduled(cron = "${app.escrow.auto-accept-cron:0 15 3 * * *}")
    public void scan() {
        try {
            int n = projectService.autoAcceptExpired();
            if (n > 0) {
                log.info("[EscrowAutoAccept] 超时自动验收放款完成，本次处理 {} 个项目", n);
            } else {
                log.debug("[EscrowAutoAccept] 本轮扫描无超时待验收项目");
            }
        } catch (Exception e) {
            // 定时任务异常不可吞：记录后等待下一轮，避免调度线程因未捕获异常被取消
            log.error("[EscrowAutoAccept] 超时自动验收扫描失败，将在下一轮重试", e);
        }
    }
}
