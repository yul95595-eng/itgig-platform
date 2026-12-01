package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.dto.AdminDtos;
import com.itgig.domain.entity.PlatformSetting;
import com.itgig.init.DemoAssetInitializer;
import com.itgig.repository.PlatformSettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 平台参数（§4.15 platform_settings）读写入口。
 * 键名锁死：platform.fee.rate / platform.requirement.autoReview /
 * withdraw.min.amount / withdraw.fee.rate / escrow.auto.accept.days，
 * 以及 §11.2（AMENDMENT v2.1）追加的 point.* 资源点体系键。
 * 读取带兜底默认值，保证未种子环境下也能启动。
 * 注意：所有金额类配置的语义单位已由「元」改为「资源点」（§11.1 / §11.2）。
 */
@Service
public class PlatformSettingsService {

    public static final String KEY_FEE_RATE = "platform.fee.rate";
    public static final String KEY_AUTO_REVIEW = "platform.requirement.autoReview";
    public static final String KEY_WITHDRAW_MIN = "withdraw.min.amount";
    public static final String KEY_WITHDRAW_FEE = "withdraw.fee.rate";
    public static final String KEY_ESCROW_AUTO_ACCEPT_DAYS = "escrow.auto.accept.days";

    /** §11.2 资源点体系配置键 */
    public static final String KEY_POINT_EXCHANGE_RATE = "point.exchange.rate";
    public static final String KEY_POINT_RECHARGE_MIN = "point.recharge.min";
    public static final String KEY_POINT_RECHARGE_OPTIONS = "point.recharge.options";
    public static final String KEY_POINT_WECHAT_QR_URL = "point.wechat.qr.url";
    public static final String KEY_POINT_SANDBOX_AUTO_CONFIRM = "point.sandbox.auto.confirm";

    public static final String DEFAULT_RECHARGE_OPTIONS = "100,500,1000,3000,5000,10000";

    private final PlatformSettingRepository repo;

    public PlatformSettingsService(PlatformSettingRepository repo) {
        this.repo = repo;
    }

    public BigDecimal feeRate() {
        return decimal(KEY_FEE_RATE, new BigDecimal("0.10"));
    }

    public boolean autoReview() {
        String v = str(KEY_AUTO_REVIEW, "true");
        return Boolean.parseBoolean(v);
    }

    /** §11.2：单位已改为资源点（原 100 元 → 1000 点） */
    public BigDecimal withdrawMinAmount() {
        return decimal(KEY_WITHDRAW_MIN, new BigDecimal("1000"));
    }

    /** §11.2：1 元 = N 资源点（两位小数，N ∈ [1,1000]） */
    public BigDecimal exchangeRate() {
        return decimal(KEY_POINT_EXCHANGE_RATE, new BigDecimal("10"));
    }

    /** §11.2：单笔充值下限（资源点） */
    public BigDecimal rechargeMin() {
        return decimal(KEY_POINT_RECHARGE_MIN, new BigDecimal("100"));
    }

    /** §11.2：快捷充值档位原始串（逗号分隔，资源点） */
    public String rechargeOptions() {
        return str(KEY_POINT_RECHARGE_OPTIONS, DEFAULT_RECHARGE_OPTIONS);
    }

    /** §11.2：快捷充值档位解析结果（供 exchange-rate 视图） */
    public List<BigDecimal> rechargeOptionsList() {
        List<BigDecimal> out = new ArrayList<>();
        for (String s : rechargeOptions().split(",")) {
            String t = s.trim();
            if (!t.isEmpty()) {
                try {
                    out.add(new BigDecimal(t));
                } catch (NumberFormatException ignored) {
                    // 脏配置直接跳过，不影响主流程
                }
            }
        }
        return out;
    }

    /**
     * §11.2：微信收款码图片 URL（相对路径 /api/uploads/**，可为空串）。
     * 库中无该键时回落到演示占位图 URL，保证未种子环境也能渲染充值面板；
     * 管理员上传真实收款码后写库覆盖。
     */
    public String wechatQrUrl() {
        return str(KEY_POINT_WECHAT_QR_URL, DemoAssetInitializer.DEMO_QR_URL);
    }

    /** §11.2：沙箱自助确认开关 */
    public boolean sandboxAutoConfirm() {
        return Boolean.parseBoolean(str(KEY_POINT_SANDBOX_AUTO_CONFIRM, "true"));
    }

    public BigDecimal withdrawFeeRate() {
        return decimal(KEY_WITHDRAW_FEE, new BigDecimal("0.01"));
    }

    public int escrowAutoAcceptDays() {
        return decimal(KEY_ESCROW_AUTO_ACCEPT_DAYS, new BigDecimal("7")).intValue();
    }

    public String str(String key, String def) {
        return repo.findByConfigKey(key).map(PlatformSetting::getConfigValue).orElse(def);
    }

    public BigDecimal decimal(String key, BigDecimal def) {
        return repo.findByConfigKey(key)
                .map(s -> new BigDecimal(s.getConfigValue()))
                .orElse(def);
    }

    @Transactional
    public void put(String key, String value, String description) {
        PlatformSetting s = repo.findByConfigKey(key).orElseGet(() -> {
            PlatformSetting n = new PlatformSetting();
            n.setConfigKey(key);
            return n;
        });
        s.setConfigValue(value);
        if (description != null) {
            s.setDescription(description);
        }
        repo.save(s);
    }

    @Transactional(readOnly = true)
    public AdminDtos.SettingsView view() {
        return new AdminDtos.SettingsView(feeRate(), autoReview(), withdrawMinAmount(),
                withdrawFeeRate(), escrowAutoAcceptDays(),
                exchangeRate(), rechargeMin(), rechargeOptions(), wechatQrUrl(), sandboxAutoConfirm());
    }

    /** §6.10 + §11.5 管理员更新平台参数（立即生效，仅影响其后新建的项目/订单快照） */
    @Transactional
    public AdminDtos.SettingsView update(AdminDtos.UpdateSettingsRequest req) {
        put(KEY_FEE_RATE, req.platformFeeRate().toPlainString(), "平台抽成率");
        put(KEY_AUTO_REVIEW, req.autoReview().toString(), "需求是否免人工审核直接上架");
        put(KEY_WITHDRAW_MIN, req.withdrawMinAmount().toPlainString(), "最低提现点数（资源点）");
        put(KEY_WITHDRAW_FEE, req.withdrawFeeRate().toPlainString(), "基础提现手续费率");
        // AMENDMENT v2.2：§5.2 托管超时自动验收天数改为可写（0 = 关闭自动验收，仅保留人工验收）
        put(KEY_ESCROW_AUTO_ACCEPT_DAYS, String.valueOf(req.escrowAutoAcceptDays()), "交付后自动验收放款天数（0 关闭）");
        // §11.2 资源点体系
        put(KEY_POINT_EXCHANGE_RATE, req.exchangeRate().toPlainString(), "1 元 = N 资源点");
        put(KEY_POINT_RECHARGE_MIN, req.rechargeMin().toPlainString(), "单笔充值下限（资源点）");
        put(KEY_POINT_RECHARGE_OPTIONS, req.rechargeOptions(), "快捷充值档位（资源点，逗号分隔）");
        put(KEY_POINT_WECHAT_QR_URL, req.wechatQrUrl() == null ? "" : req.wechatQrUrl(), "微信收款码图片 URL");
        put(KEY_POINT_SANDBOX_AUTO_CONFIRM, String.valueOf(req.sandboxAutoConfirm()), "沙箱自助确认到账开关");
        return view();
    }

    /** 供资金类服务统一取“找不到配置即报错”的严格读取 */
    @Transactional(readOnly = true)
    public BigDecimal requireDecimal(String key) {
        return repo.findByConfigKey(key)
                .map(s -> new BigDecimal(s.getConfigValue()))
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "平台参数缺失: " + key));
    }
}
