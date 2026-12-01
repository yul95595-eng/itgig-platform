package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.common.PageResult;
import com.itgig.dto.UserDtos.ChangePasswordRequest;
import com.itgig.dto.UserDtos.GrowthView;
import com.itgig.dto.UserDtos.RealnameRequest;
import com.itgig.dto.UserDtos.UpdateProfileRequest;
import com.itgig.dto.UserDtos.UserView;
import com.itgig.security.CurrentUser;
import com.itgig.service.GrowthService;
import com.itgig.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/**
 * SPEC §6.9 用户与资料端点。
 * UserView 永不含密码字段（DTO 层面即无该属性）；
 * /me 系列写操作 userId 只取自 SecurityPrincipal。
 */
@RestController
@RequestMapping("/api")
public class UserController {

    private final UserService userService;
    private final GrowthService growthService;

    public UserController(UserService userService, GrowthService growthService) {
        this.userService = userService;
        this.growthService = growthService;
    }

    /** 开发者公开主页（脱敏：不含手机号/邮箱/余额） */
    @GetMapping("/users/{id}")
    public ApiResponse<UserView> publicProfile(@PathVariable Long id) {
        return ApiResponse.ok(userService.publicView(id));
    }

    /** 开发者搜索：q/category/minRating/sort(rating|orders|growth) */
    @GetMapping("/developers")
    public ApiResponse<PageResult<UserView>> developers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false, defaultValue = "rating") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(userService.developers(q, category, minRating, sort, page, size));
    }

    /** 修改本人资料 */
    @PutMapping("/users/me")
    public ApiResponse<UserView> updateProfile(@Valid @RequestBody UpdateProfileRequest req) {
        return ApiResponse.ok(userService.updateProfile(CurrentUser.userId(), req));
    }

    /** 修改密码：旧密码校验失败 → 4003 */
    @PostMapping("/users/me/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        userService.changePassword(CurrentUser.userId(), req);
        return ApiResponse.ok(null);
    }

    /** 提交实名认证 → PENDING，等待管理员审核（实名门槛 2003 的前置流程） */
    @PostMapping("/users/me/realname")
    public ApiResponse<UserView> submitRealname(@Valid @RequestBody RealnameRequest req) {
        return ApiResponse.ok(userService.submitRealname(CurrentUser.userId(), req));
    }

    /** 每日签到：+5 成长值，一天一次幂等（重复 5006/409） */
    @PostMapping("/users/me/checkin")
    public ApiResponse<GrowthView> checkin() {
        return ApiResponse.ok(growthService.checkin(CurrentUser.userId()));
    }

    /** 成长值与等级权益（§5.3/§5.4） */
    @GetMapping("/users/me/growth")
    public ApiResponse<GrowthView> growth() {
        return ApiResponse.ok(userService.growth(CurrentUser.userId()));
    }
}
