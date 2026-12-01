package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.enums.NotificationType;
import com.itgig.dto.NotificationDtos.NotificationView;
import com.itgig.security.CurrentUser;
import com.itgig.security.JwtService;
import com.itgig.security.SecurityPrincipal;
import com.itgig.service.NotificationService;
import com.itgig.service.SseService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * SPEC §6.8 通知端点 + SSE 实时流（技术亮点）。
 * /stream 在 SecurityConfig 中 permitAll（EventSource 无法携带 Authorization 头），
 * 因此 token 走 query 参数并在此【手动校验】——校验失败一律 401，绝不放行匿名订阅。
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final SseService sseService;
    private final JwtService jwtService;

    public NotificationController(NotificationService notificationService,
                                  SseService sseService,
                                  JwtService jwtService) {
        this.notificationService = notificationService;
        this.sseService = sseService;
        this.jwtService = jwtService;
    }

    @GetMapping
    public ApiResponse<PageResult<NotificationView>> list(
            @RequestParam(required = false) NotificationType type,
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(notificationService.page(CurrentUser.userId(), type, unreadOnly, page, size));
    }

    @PutMapping("/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(id, CurrentUser.userId());
        return ApiResponse.ok(null);
    }

    /** 全部已读：data 为本次标记条数 */
    @PutMapping("/read-all")
    public ApiResponse<Integer> markAllRead() {
        return ApiResponse.ok(notificationService.markAllRead(CurrentUser.userId()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        // 服务内校验归属：不能删除他人通知
        notificationService.delete(id, CurrentUser.userId());
        return ApiResponse.ok(null);
    }

    /** SSE 实时推送流：GET /api/notifications/stream?token=<JWT>（query 传 token 并强制校验） */
    @GetMapping(value = "/stream", produces = "text/event-stream")
    public SseEmitter stream(@RequestParam String token) {
        SecurityPrincipal principal;
        try {
            principal = jwtService.parse(token);
        } catch (Exception e) {
            // 任何解析失败（过期/篡改/格式错）都视为未登录
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "SSE token 无效或已过期");
        }
        return sseService.subscribe(principal.getUserId());
    }
}
