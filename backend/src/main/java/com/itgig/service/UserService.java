package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.common.PageResult;
import com.itgig.domain.entity.User;
import com.itgig.domain.entity.UserGrowth;
import com.itgig.domain.entity.UserRole;
import com.itgig.domain.entity.Wallet;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.Role;
import com.itgig.dto.UserDtos;
import com.itgig.dto.UserDtos.ChangePasswordRequest;
import com.itgig.dto.UserDtos.GrowthView;
import com.itgig.dto.UserDtos.RealnameRequest;
import com.itgig.dto.UserDtos.UpdateProfileRequest;
import com.itgig.dto.UserDtos.UserView;
import com.itgig.repository.UserRepository;
import com.itgig.repository.UserRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/**
 * 用户与资料（SPEC §6.9）。
 * 隐私规则：UserView 永不含 password_hash；balance/frozenAmount 仅本人或管理员可见。
 */
@Service
public class UserService {

    private final UserRepository userRepo;
    private final UserRoleRepository roleRepo;
    private final GrowthService growthService;
    private final WalletService walletService;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepo,
                       UserRoleRepository roleRepo,
                       GrowthService growthService,
                       WalletService walletService,
                       PasswordEncoder passwordEncoder) {
        this.userRepo = userRepo;
        this.roleRepo = roleRepo;
        this.growthService = growthService;
        this.walletService = walletService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public User require(Long id) {
        return userRepo.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在: " + id));
    }

    @Transactional(readOnly = true)
    public List<Role> rolesOf(Long userId) {
        return roleRepo.findByUserId(userId).stream().map(UserRole::getRole).toList();
    }

    public boolean hasRole(User u, Role role) {
        return u.getRoleRecords().stream().anyMatch(r -> r.getRole() == role);
    }

    /**
     * 组装 UserView（SPEC §6.2 字段锁死）。
     * @param showBalance 仅本人或管理员为 true
     */
    @Transactional(readOnly = true)
    public UserView view(User u, boolean showBalance) {
        UserGrowth g = growthService.getOrCreate(u.getId());
        Wallet w = showBalance ? walletService.getOrCreate(u.getId()) : null;
        return UserView.from(u, rolesOf(u.getId()), g, w, showBalance);
    }

    @Transactional(readOnly = true)
    public UserView view(Long userId, boolean showBalance) {
        return view(require(userId), showBalance);
    }

    /** 公开主页视图（不含余额） */
    @Transactional(readOnly = true)
    public UserView publicView(Long userId) {
        return view(require(userId), false);
    }

    /**
     * 开发者市场（§6.9）：q 模糊匹配昵称/用户名/技能/简介，category 匹配技能，
     * minRating 过滤 devRatingAvg，sort = rating|orders|growth。
     */
    @Transactional(readOnly = true)
    public PageResult<UserView> developers(String q, String category, BigDecimal minRating,
                                           String sort, int page, int size) {
        List<User> all = userRepo.findAllDevelopers();
        String kw = q == null ? null : q.trim().toLowerCase();
        List<User> filtered = all.stream()
                .filter(u -> u.getAccountStatus() == AccountStatus.ACTIVE)
                .filter(u -> kw == null || kw.isEmpty() || matches(u, kw))
                .filter(u -> category == null || category.isBlank()
                        || (u.getSkills() != null && u.getSkills().toLowerCase().contains(category.toLowerCase())))
                .filter(u -> minRating == null || u.getDevRatingAvg().compareTo(minRating) >= 0)
                .sorted(comparator(sort == null ? "rating" : sort))
                .toList();
        int p = Math.max(page, 0);
        int s = WalletService.clampSize(size);
        int from = Math.min(p * s, filtered.size());
        int to = Math.min(from + s, filtered.size());
        List<UserView> content = filtered.subList(from, to).stream()
                .map(u -> view(u, false))
                .toList();
        return PageResult.of(content, p, s, filtered.size());
    }

    private boolean matches(User u, String kw) {
        return contains(u.getNickname(), kw) || contains(u.getUsername(), kw)
                || contains(u.getSkills(), kw) || contains(u.getBio(), kw) || contains(u.getCity(), kw);
    }

    private static boolean contains(String v, String kw) {
        return v != null && v.toLowerCase().contains(kw);
    }

    private Comparator<User> comparator(String sort) {
        return switch (sort) {
            case "orders" -> Comparator.comparing(
                    (User u) -> growthService.completedCountOf(u.getId())).reversed()
                    .thenComparing(User::getId);
            case "growth" -> Comparator.comparing(
                    (User u) -> growthService.growthValueOf(u.getId())).reversed()
                    .thenComparing(User::getId);
            default -> Comparator.comparing(User::getDevRatingAvg).reversed()
                    .thenComparing(Comparator.comparing(User::getDevRatingCount).reversed())
                    .thenComparing(User::getId);
        };
    }

    /**
     * 修改资料。§5.3：资料完整度首次跨越 80% 阈值送 +100 成长值。
     * 实现口径：以“修改前完整度 < 80 且修改后 >= 80”判定首次，避免依赖额外标记列。
     */
    @Transactional
    public UserView updateProfile(Long userId, UpdateProfileRequest req) {
        User u = require(userId);
        int before = UserDtos.completeness(u);
        if (req.nickname() != null) {
            u.setNickname(blankToNull(req.nickname()));
        }
        if (req.phone() != null) {
            u.setPhone(blankToNull(req.phone()));
        }
        if (req.city() != null) {
            u.setCity(blankToNull(req.city()));
        }
        if (req.bio() != null) {
            u.setBio(blankToNull(req.bio()));
        }
        if (req.skills() != null) {
            u.setSkills(ViewMapper.join(req.skills()));
        }
        if (req.yearsOfExperience() != null) {
            u.setYearsOfExperience(req.yearsOfExperience());
        }
        if (req.avatarUrl() != null) {
            u.setAvatarUrl(blankToNull(req.avatarUrl()));
        }
        userRepo.save(u);
        int after = UserDtos.completeness(u);
        if (before < 80 && after >= 80) {
            growthService.onProfileCompleteThreshold(userId);
        }
        return view(u, true);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest req) {
        User u = require(userId);
        if (!passwordEncoder.matches(req.oldPassword(), u.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "原密码不正确");
        }
        if (req.oldPassword().equals(req.newPassword())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "新密码不得与原密码相同");
        }
        u.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepo.save(u);
    }

    /** 提交实名认证 → PENDING，等待管理员审核；身份证仅存掩码 */
    @Transactional
    public UserView submitRealname(Long userId, RealnameRequest req) {
        User u = require(userId);
        if (u.getRealnameStatus() == RealnameStatus.VERIFIED) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "该账号已完成实名认证");
        }
        if (u.getRealnameStatus() == RealnameStatus.PENDING) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "实名申请正在审核中");
        }
        u.setRealName(req.realName().trim());
        u.setIdCardNoMasked(maskIdCard(req.idCardNo()));
        u.setRealnameStatus(RealnameStatus.PENDING);
        userRepo.save(u);
        return view(u, true);
    }

    /** 管理员审核通过（§5.3 实名认证通过 +200，仅 PENDING→VERIFIED 触发一次） */
    @Transactional
    public User approveRealname(Long userId) {
        User u = require(userId);
        if (u.getRealnameStatus() == RealnameStatus.VERIFIED) {
            return u;
        }
        u.setRealnameStatus(RealnameStatus.VERIFIED);
        userRepo.save(u);
        growthService.onRealnameVerified(userId);
        return u;
    }

    @Transactional
    public User rejectRealname(Long userId, String reason) {
        User u = require(userId);
        if (u.getRealnameStatus() == RealnameStatus.VERIFIED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "已认证账号不可驳回");
        }
        u.setRealnameStatus(RealnameStatus.REJECTED);
        userRepo.save(u);
        return u;
    }

    @Transactional
    public User setAccountStatus(Long userId, AccountStatus status) {
        User u = require(userId);
        u.setAccountStatus(status);
        return userRepo.save(u);
    }

    @Transactional(readOnly = true)
    public GrowthView growth(Long userId) {
        return growthService.growthView(userId);
    }

    /** 身份证掩码：保留前 6 后 4，中间固定 8 个 * */
    public static String maskIdCard(String idCardNo) {
        if (idCardNo == null || idCardNo.length() < 10) {
            return "****";
        }
        return idCardNo.substring(0, 6) + "********" + idCardNo.substring(idCardNo.length() - 4);
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
