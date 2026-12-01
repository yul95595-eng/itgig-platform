package com.itgig.dto;

import com.itgig.domain.entity.User;
import com.itgig.domain.entity.UserGrowth;
import com.itgig.domain.entity.Wallet;
import com.itgig.domain.enums.AccountStatus;
import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.enums.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** SPEC §6.9 / §6.2 用户相关 DTO。UserView 永不包含 password_hash。 */
public final class UserDtos {

    private UserDtos() {
    }

    public record UpdateProfileRequest(
            @Size(max = 50) String nickname,
            @Size(max = 20) String phone,
            @Size(max = 50) String city,
            @Size(max = 500) String bio,
            List<String> skills,
            Integer yearsOfExperience,
            @Size(max = 255) String avatarUrl
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank String oldPassword,
            @NotBlank @Size(min = 6, max = 64) String newPassword
    ) {
    }

    /** 实名认证申请：身份证号仅落掩码，原文不入库 */
    public record RealnameRequest(
            @NotBlank @Size(max = 50) String realName,
            @NotBlank @Pattern(regexp = "^\\d{17}[\\dXx]$", message = "身份证号格式不正确") String idCardNo
    ) {
    }

    /** 需求卡片内嵌客户信息 / 会话对端信息（§6.3、§6.8） */
    public record UserBrief(Long id, String nickname, String avatarUrl,
                            BigDecimal clientRatingAvg, Integer clientRatingCount,
                            BigDecimal devRatingAvg, Integer devRatingCount,
                            Integer completedProjects, Integer level, String levelName,
                            List<String> skills, String bio) {

        public static UserBrief from(User u, Integer level, String levelName) {
            return new UserBrief(u.getId(), u.getNickname(), u.getAvatarUrl(),
                    u.getClientRatingAvg(), u.getClientRatingCount(),
                    u.getDevRatingAvg(), u.getDevRatingCount(), u.getCompletedProjects(),
                    level, levelName, splitSkills(u.getSkills()), u.getBio());
        }
    }

    /**
     * 完整用户视图（§6.2 字段锁死）。
     * balance/frozenAmount 仅对本人或管理员可见，对游客/他人返回 null（隐私保护，字段名仍按 SPEC）。
     */
    public record UserView(
            Long id, String username, String nickname, String email, String avatarUrl,
            String phone, String bio, String city, List<String> skills, Integer yearsOfExperience,
            List<Role> roles, AccountStatus accountStatus, RealnameStatus realnameStatus,
            BigDecimal clientRatingAvg, Integer clientRatingCount,
            BigDecimal devRatingAvg, Integer devRatingCount,
            Integer completedProjects, BigDecimal totalEarned,
            Integer growthValue, Integer level, String levelName,
            Integer profileCompleteness, BigDecimal balance, BigDecimal frozenAmount,
            LocalDateTime createdAt
    ) {
        public static UserView from(User u, List<Role> roles, UserGrowth g, Wallet w, boolean showBalance) {
            int growthValue = g == null ? 0 : g.getGrowthValue();
            int level = g == null ? 1 : g.getLevel();
            BigDecimal balance = showBalance && w != null ? w.getBalance() : null;
            BigDecimal frozen = showBalance && w != null ? w.getFrozenAmount() : null;
            return new UserView(u.getId(), u.getUsername(), u.getNickname(), u.getEmail(), u.getAvatarUrl(),
                    u.getPhone(), u.getBio(), u.getCity(), splitSkills(u.getSkills()), u.getYearsOfExperience(),
                    roles, u.getAccountStatus(), u.getRealnameStatus(),
                    u.getClientRatingAvg(), u.getClientRatingCount(), u.getDevRatingAvg(), u.getDevRatingCount(),
                    u.getCompletedProjects(), u.getTotalEarned(),
                    growthValue, level, levelNameOf(level), completeness(u),
                    balance, frozen, u.getCreatedAt());
        }
    }

    /** §5.3 六级等级名（单一来源，GrowthService 亦引用本方法，避免两处漂移） */
    public static String levelNameOf(int level) {
        String[] names = {"新手开发者", "初级开发者", "中级开发者", "高级开发者", "资深开发者", "专家开发者"};
        return names[Math.min(Math.max(level, 1), names.length) - 1];
    }

    /** §5.3/§5.4 成长值视图（GET /api/users/me/growth） */
    public record GrowthView(Integer growthValue, Integer level, String levelName,
                             Integer nextLevelThreshold, Integer progressPercent,
                             Integer completedCount, Integer fiveStarCount,
                             BigDecimal feeDiscount, List<String> benefits) {
    }

    public static List<String> splitSkills(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return List.of(csv.split(","));
    }

    /**
     * 资料完整度：昵称/电话/城市/简介/技能/经验年限/头像 共 7 项，每项 ~10%，基础项 30%。
     * （§5.3 “资料完整度首次 ≥80% 送 +100” 的判定口径，前后端统一使用本公式。）
     */
    public static int completeness(User u) {
        int filled = 0;
        if (notBlank(u.getNickname())) filled++;
        if (notBlank(u.getPhone())) filled++;
        if (notBlank(u.getCity())) filled++;
        if (notBlank(u.getBio())) filled++;
        if (notBlank(u.getSkills())) filled++;
        if (u.getYearsOfExperience() != null) filled++;
        if (notBlank(u.getAvatarUrl())) filled++;
        return Math.min(100, 30 + filled * 10);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String levelName(int level) {
        return switch (level) {
            case 1 -> "新手开发者";
            case 2 -> "初级开发者";
            case 3 -> "中级开发者";
            case 4 -> "高级开发者";
            case 5 -> "资深开发者";
            default -> "专家开发者";
        };
    }
}
