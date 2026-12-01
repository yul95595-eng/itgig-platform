package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.domain.entity.User;
import com.itgig.domain.entity.UserGrowth;
import com.itgig.dto.UserDtos;
import com.itgig.repository.UserGrowthRepository;
import com.itgig.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * SPEC §5.3 / §5.4 成长值与等级权益。
 * 规则表（数值逐字对齐 SPEC；§11.1 AMENDMENT v2.1 后金额单位为「资源点」）：
 *  - 项目结算完成：+50 + min(450, floor(点数/1000)*5)（1000 点 = ¥100 档 +5）
 *  - 收到 5 星评价 +50；收到 4 星评价 +20
 *  - 资料完整度首次 ≥80% +100（由 UserService 在跨越阈值时调用）
 *  - 实名认证通过 +200
 *  - 每日签到 +5（last_checkin_date 幂等，重复签到 5006）
 * 等级阈值：Lv1 0 / Lv2 500 / Lv3 1000 / Lv4 2000 / Lv5 5000 / Lv6 ≥10000
 * 权益折扣：Lv1-2 无折扣(基础提现费率1%)；Lv3-4 抽成9折(10%折扣，提现0.9%)；
 *           Lv5 抽成8折(20%折扣，免提现费)；Lv6 抽成7折(30%折扣，免提现费+推荐排序)。
 */
@Service
public class GrowthService {

    /** 6 级门槛（等级 i 从 THRESHOLDS[i-1] 起） */
    public static final int[] THRESHOLDS = {0, 500, 1000, 2000, 5000, 10000};



    private final UserGrowthRepository growthRepo;
    private final UserRepository userRepo;

    public GrowthService(UserGrowthRepository growthRepo, UserRepository userRepo) {
        this.growthRepo = growthRepo;
        this.userRepo = userRepo;
    }

    @Transactional
    public UserGrowth getOrCreate(Long userId) {
        return growthRepo.findByUserId(userId).orElseGet(() -> {
            UserGrowth g = new UserGrowth();
            g.setUserId(userId);
            g.setGrowthValue(0);
            g.setLevel(1);
            g.setCompletedCount(0);
            g.setFiveStarCount(0);
            return growthRepo.save(g);
        });
    }

    /** 累加成长值并即时重算等级 */
    @Transactional
    public UserGrowth award(Long userId, int points) {
        UserGrowth g = getOrCreate(userId);
        g.setGrowthValue(g.getGrowthValue() + Math.max(0, points));
        g.setLevel(levelOf(g.getGrowthValue()));
        return growthRepo.save(g);
    }

    public static int levelOf(int growthValue) {
        int lv = 1;
        for (int i = 0; i < THRESHOLDS.length; i++) {
            if (growthValue >= THRESHOLDS[i]) {
                lv = i + 1;
            }
        }
        return lv;
    }

    public String levelName(int level) {
        // 等级名单一来源在 UserDtos（§5.3 六级）
        return com.itgig.dto.UserDtos.levelNameOf(level);
    }

    /** §5.4 抽成折扣：Lv3-4=0.10，Lv5=0.20，Lv6=0.30，其余 0 */
    public BigDecimal feeDiscount(int level) {
        return switch (level) {
            case 3, 4 -> new BigDecimal("0.10");
            case 5 -> new BigDecimal("0.20");
            case 6 -> new BigDecimal("0.30");
            default -> BigDecimal.ZERO;
        };
    }

    /** §5.4 提现费率：Lv1-2=1%，Lv3-4=0.9%，Lv5-6 免 */
    public BigDecimal withdrawFeeRate(int level) {
        return switch (level) {
            case 1, 2 -> new BigDecimal("0.01");
            case 3, 4 -> new BigDecimal("0.009");
            default -> BigDecimal.ZERO;
        };
    }

    public String feeDiscountLabel(int level) {
        BigDecimal d = feeDiscount(level);
        if (d.compareTo(BigDecimal.ZERO) == 0) {
            return "无折扣";
        }
        // 折扣 0.10 → 抽成 9 折
        BigDecimal zhe = BigDecimal.TEN.subtract(d.multiply(BigDecimal.TEN));
        return "抽成" + zhe.stripTrailingZeros().toPlainString() + "折";
    }

    public List<String> benefits(int level) {
        return switch (level) {
            case 1 -> List.of("平台标准抽成", "提现手续费 1%");
            case 2 -> List.of("平台标准抽成", "提现手续费 1%");
            case 3 -> List.of("平台抽成 9 折", "提现手续费 0.9%");
            case 4 -> List.of("平台抽成 9 折", "提现手续费 0.9%");
            case 5 -> List.of("平台抽成 8 折", "免提现手续费");
            default -> List.of("平台抽成 7 折", "免提现手续费", "投标推荐排序加权");
        };
    }

    /** §11.1：项目结算成长值 50 + min(450, floor(points/1000)*5)（points=资源点），并累计完成数 */
    @Transactional
    public void onProjectSettled(Long developerId, BigDecimal price) {
        UserGrowth g = getOrCreate(developerId);
        int base = 50;
        int bonus = price.divide(BigDecimal.valueOf(1000), 0, RoundingMode.FLOOR)
                .multiply(BigDecimal.valueOf(5)).intValue();
        bonus = Math.min(450, Math.max(0, bonus));
        g.setCompletedCount(g.getCompletedCount() + 1);
        g.setGrowthValue(g.getGrowthValue() + base + bonus);
        g.setLevel(levelOf(g.getGrowthValue()));
        growthRepo.save(g);
    }

    /** §5.3 收到评价：5星+50（并累计五星数），4星+20 */
    @Transactional
    public void onReviewReceived(Long toUserId, int score) {
        UserGrowth g = getOrCreate(toUserId);
        if (score == 5) {
            g.setFiveStarCount(g.getFiveStarCount() + 1);
            g.setGrowthValue(g.getGrowthValue() + 50);
        } else if (score == 4) {
            g.setGrowthValue(g.getGrowthValue() + 20);
        }
        g.setLevel(levelOf(g.getGrowthValue()));
        growthRepo.save(g);
    }

    /** §5.3 实名认证通过 +200 */
    @Transactional
    public void onRealnameVerified(Long userId) {
        award(userId, 200);
    }

    /** §5.3 资料完整度首次达到 ≥80% +100（仅跨越阈值当次触发） */
    @Transactional
    public void onProfileCompleteThreshold(Long userId) {
        award(userId, 100);
    }

    /** §5.3 每日签到 +5；同日重复 → 5006 */
    @Transactional
    public UserDtos.GrowthView checkin(Long userId) {
        User u = userRepo.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        LocalDate today = LocalDate.now();
        if (today.equals(u.getLastCheckinDate())) {
            throw new BusinessException(ErrorCode.ALREADY_CHECKED_IN);
        }
        u.setLastCheckinDate(today);
        userRepo.save(u);
        award(userId, 5);
        return growthView(userId);
    }

    /** §6.3 GET /api/users/me/growth 视图 */
    @Transactional(readOnly = true)
    public UserDtos.GrowthView growthView(Long userId) {
        UserGrowth g = getOrCreate(userId);
        int level = g.getLevel();
        int nextThreshold = level < 6 ? THRESHOLDS[level] : THRESHOLDS[5];
        int curBase = THRESHOLDS[level - 1];
        int progressPercent = level >= 6 ? 100
                : (int) Math.floor(100.0 * (g.getGrowthValue() - curBase) / (nextThreshold - curBase));
        return new UserDtos.GrowthView(
                g.getGrowthValue(), level, levelName(level),
                level >= 6 ? null : nextThreshold, Math.min(progressPercent, 100),
                g.getCompletedCount(), g.getFiveStarCount(),
                feeDiscount(level), benefits(level));
    }

    /** 等级（供视图组装，找不到记录按 Lv1） */
    @Transactional(readOnly = true)
    public int levelOfUser(Long userId) {
        return growthRepo.findByUserId(userId).map(UserGrowth::getLevel).orElse(1);
    }

    /** 成长值（供开发者市场 sort=growth 排序） */
    @Transactional(readOnly = true)
    public int growthValueOf(Long userId) {
        return growthRepo.findByUserId(userId).map(UserGrowth::getGrowthValue).orElse(0);
    }

    /** 完成项目数（供开发者市场 sort=orders 排序） */
    @Transactional(readOnly = true)
    public int completedCountOf(Long userId) {
        return growthRepo.findByUserId(userId).map(UserGrowth::getCompletedCount).orElse(0);
    }
}
