package com.itgig.domain.entity;

import com.itgig.domain.enums.WithdrawMethod;
import com.itgig.domain.enums.WithdrawStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SPEC §4.10 withdrawal_requests（提现审核，流程见 §5.6 / §11.4.5）。
 * 申请即冻结（WITHDRAW_HOLD/OUT），审核通过才真正出金，驳回则解冻退回。
 * AMENDMENT v2.1：amount 语义改为【资源点数】（列名不变，§11.1）；
 * 额外快照申请时汇率与折算人民币金额（§11.4.5），保证改汇率后历史单自洽。
 */
@Entity
@Table(name = "withdrawal_requests")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class WithdrawalRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 提现资源点数（§11.1：列名保留 amount，语义=点数） */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /** §11.4.5：申请时汇率快照（1 元 = exchange_rate 资源点） */
    @Column(name = "exchange_rate", precision = 8, scale = 2)
    private BigDecimal exchangeRate;

    /** §11.4.5：points / 快照汇率 折算的人民币金额 */
    @Column(name = "amount_cny", precision = 12, scale = 2)
    private BigDecimal amountCny;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WithdrawMethod method;

    @Column(name = "account_info", length = 255)
    private String accountInfo;

    @Column(name = "real_name", length = 50)
    private String realName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WithdrawStatus status = WithdrawStatus.PENDING;

    @Column(name = "admin_id")
    private Long adminId;

    @Column(name = "admin_remark", length = 255)
    private String adminRemark;

    /** 关联的账本流水号（WITHDRAW_HOLD 对应记录） */
    @Column(name = "txn_no", length = 40)
    private String txnNo;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
