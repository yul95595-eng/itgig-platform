package com.itgig.domain.entity;

import com.itgig.domain.enums.TransactionStatus;
import com.itgig.domain.enums.TransactionType;
import com.itgig.domain.enums.TxnDirection;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SPEC §4.9 wallet_transactions（不可变账本）。
 * 只允许 INSERT，禁止 UPDATE/DELETE——对账与审计的唯一依据。
 * 每条记录必须快照写入后的 balance_after / frozen_after。
 */
@Entity
@Table(name = "wallet_transactions", uniqueConstraints =
        @UniqueConstraint(name = "uq_txn_no", columnNames = "txn_no"))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class WalletTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "txn_no", nullable = false, length = 40)
    private String txnNo;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id")
    private Wallet wallet;

    @Column(name = "wallet_id", insertable = false, updatable = false)
    private Long walletId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TxnDirection direction;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 12, scale = 2)
    private BigDecimal balanceAfter;

    @Column(name = "frozen_after", nullable = false, precision = 12, scale = 2)
    private BigDecimal frozenAfter;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "ref_type", length = 30)
    private String refType;

    @Column(name = "ref_id")
    private Long refId;

    @Column(length = 255)
    private String remark;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 派生只读列镜像赋值，避免新账本记录同事务内 getWalletId() 为 null */
    public void setWallet(Wallet wallet) {
        this.wallet = wallet;
        this.walletId = wallet == null ? null : wallet.getId();
    }
}
