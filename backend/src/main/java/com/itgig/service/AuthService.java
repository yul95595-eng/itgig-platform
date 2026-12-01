package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.domain.entity.User;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.Role;
import com.itgig.dto.AuthDtos.AuthResult;
import com.itgig.dto.AuthDtos.LoginRequest;
import com.itgig.dto.AuthDtos.RegisterRequest;
import com.itgig.dto.UserDtos.UserView;
import com.itgig.repository.UserRepository;
import com.itgig.security.CurrentUser;
import com.itgig.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 认证（SPEC §6.2）。
 * 注册必须在同一事务内写 users + user_roles + wallets + user_growth 四张表
 * （修正旧项目“注册无事务、钱包/成长值缺失”缺陷）；ADMIN 角色禁止自注册。
 */
@Service
public class AuthService {

    private final UserRepository userRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserService userService;
    private final WalletService walletService;
    private final GrowthService growthService;
    private final NotificationService notificationService;

    public AuthService(UserRepository userRepo,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       UserService userService,
                       WalletService walletService,
                       GrowthService growthService,
                       NotificationService notificationService) {
        this.userRepo = userRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userService = userService;
        this.walletService = walletService;
        this.growthService = growthService;
        this.notificationService = notificationService;
    }

    /** 注册 + 直接登录返回 token */
    @Transactional
    public AuthResult register(RegisterRequest req) {
        List<Role> roles = req.roles() == null ? List.of() : req.roles();
        if (roles.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "至少选择一个身份（CLIENT / DEVELOPER）");
        }
        if (roles.contains(Role.ADMIN)) {
            // 管理员不可自注册，防止提权
            throw new BusinessException(ErrorCode.FORBIDDEN, "不允许注册管理员账号");
        }
        if (userRepo.existsByUsername(req.username())) {
            throw new BusinessException(ErrorCode.DUPLICATE_USERNAME);
        }
        if (userRepo.existsByEmail(req.email())) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
        User u = new User();
        u.setUsername(req.username().trim());
        u.setEmail(req.email().trim());
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        u.setNickname(req.nickname() == null || req.nickname().isBlank() ? req.username().trim() : req.nickname());
        u.setPhone(req.phone());
        u.setCity(req.city());
        u.setSkills(req.skills() == null ? null : String.join(",", req.skills()));
        u.setAccountStatus(AccountStatus.ACTIVE);
        u.setRealnameStatus(RealnameStatus.UNVERIFIED);
        u.setClientRatingAvg(java.math.BigDecimal.ZERO);
        u.setDevRatingAvg(java.math.BigDecimal.ZERO);
        roles.forEach(u::assignRole);
        User saved = userRepo.save(u);

        // 同事务初始化资金账户与成长值档案
        walletService.getOrCreate(saved.getId());
        growthService.getOrCreate(saved.getId());

        notificationService.notify(saved.getId(), com.itgig.domain.enums.NotificationType.SYSTEM,
                "欢迎加入 ITGig 智接", "账号创建成功，完善资料与实名认证可解锁更多能力。", "/me");

        return buildAuthResult(saved);
    }

    @Transactional(readOnly = true)
    public AuthResult login(LoginRequest req) {
        User u = userRepo.findByUsername(req.username().trim())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));
        if (!passwordEncoder.matches(req.password(), u.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        // 非 ACTIVE 账号一律拒绝登录（§4.1 / 2004）
        if (u.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.ACCOUNT_NOT_ACTIVE,
                    u.getAccountStatus() == AccountStatus.BANNED ? "账号已被封禁" : "账号已被冻结");
        }
        return buildAuthResult(u);
    }

    /** 无状态 JWT：登出仅由前端丢弃 token，服务端无会话需要清理 */
    public void logout() {
        // no-op
    }

    /** 当前登录用户（身份只来自 SecurityPrincipal） */
    @Transactional(readOnly = true)
    public UserView me() {
        return userService.view(CurrentUser.userId(), true);
    }

    private AuthResult buildAuthResult(User u) {
        List<Role> roles = userService.rolesOf(u.getId());
        String token = jwtService.generateToken(u.getId(), u.getUsername(), roles);
        return new AuthResult(token, "Bearer", jwtService.expiresInSeconds(), userService.view(u, true));
    }
}
