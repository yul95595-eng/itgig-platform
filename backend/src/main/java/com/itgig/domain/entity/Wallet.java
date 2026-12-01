package com.itgig.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SPEC §4.8 wallets。
 * balance / frozen_amount 永不为负（违反抛 5002）；所有变更必须走 WalletService 并同步写账本。
 */
@Entity
@Table(name = "wallets", uniqueConstraints =
        @UniqueConstraint(name = "uq_wallets_user", columnNames = "user_id"))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(name = "frozen_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal frozenAmount = BigDecimal.ZERO;

    @Column(name = "total_income", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalIncome = BigDecimal.ZERO;

    @Column(name = "total_expense", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalExpense = BigDecimal.ZERO;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
