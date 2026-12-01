package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.dto.AuthDtos.AuthResult;
import com.itgig.dto.AuthDtos.LoginRequest;
import com.itgig.dto.AuthDtos.RegisterRequest;
import com.itgig.dto.UserDtos.UserView;
import com.itgig.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SPEC §6.2 认证端点。控制器保持薄：全部业务在 AuthService（事务边界在 service）。
 * 注意：register/login 为公开路径（SecurityConfig permitAll）；me/logout 需登录。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** 注册：同事务初始化钱包与成长档案（修正旧项目无事务问题） */
    @PostMapping("/register")
    public ApiResponse<AuthResult> register(@Valid @RequestBody RegisterRequest req) {
        return ApiResponse.ok(authService.register(req));
    }

    /** 登录：签发 JWT；非 ACTIVE 账号拒绝（2004） */
    @PostMapping("/login")
    public ApiResponse<AuthResult> login(@Valid @RequestBody LoginRequest req) {
        return ApiResponse.ok(authService.login(req));
    }

    /** 登出：无状态 JWT，服务端仅返回成功（data=null） */
    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        authService.logout();
        return ApiResponse.ok(null);
    }

    /** 当前登录用户（身份只取自 SecurityPrincipal，绝不接受请求参数中的 userId） */
    @GetMapping("/me")
    public ApiResponse<UserView> me() {
        return ApiResponse.ok(authService.me());
    }
}
