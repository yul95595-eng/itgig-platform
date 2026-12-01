package com.itgig.domain.entity;

import com.itgig.domain.enums.RechargeOrderStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SPEC §11.3 recharge_orders（第 16 张表，AMENDMENT v2.1）。
 * 单位=资源点。exchange_rate 为下单时汇率快照（1 元 = N 资源点），
 * 保证管理员调整汇率后历史订单的点数与元金额仍自洽。
 * 下单只落单，不动钱包、不写账本；到账（沙箱确认/管理员审核）才产生 RECHARGE/IN 流水。
 */
@Entity
@Table(name = "recharge_orders", uniqueConstraints =
        @UniqueConstraint(name = "uq_recharge_order_no", columnNames = "order_no"))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class RechargeOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_no", nullable = false, unique = true, length = 40)
    private String orderNo;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 充值资源点数 */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal points;

    /** 下单时汇率快照：1 元 = exchange_rate 资源点 */
    @Column(name = "exchange_rate", nullable = false, precision = 8, scale = 2)
    private BigDecimal exchangeRate;

    /** 应付人民币 = points / exchange_rate（HALF_UP 2 位） */
    @Column(name = "amount_cny", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountCny;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RechargeOrderStatus status;

    @Column(name = "pay_channel", nullable = false, length = 20)
    private String payChannel = "WECHAT_QR";

    @Column(name = "qr_url", length = 255)
    private String qrUrl;

    @Column(length = 255)
    private String note;

    /** USER_SANDBOX（沙箱自助确认） / ADMIN（管理员审核） */
    @Column(name = "confirmed_by", length = 20)
    private String confirmedBy;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
