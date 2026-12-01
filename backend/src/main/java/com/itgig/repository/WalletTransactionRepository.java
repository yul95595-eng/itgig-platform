package com.itgig.repository;

import com.itgig.domain.entity.WalletTransaction;
import com.itgig.domain.enums.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;

public interface WalletTransactionRepository
        extends JpaRepository<WalletTransaction, Long>, JpaSpecificationExecutor<WalletTransaction> {

    long countByUserId(Long userId);

    List<WalletTransaction> findByProjectId(Long projectId);

    /** 平台收入 = PLATFORM_FEE 账本合计（§5.2 记账在 platform 系统账号维度） */
    @Query("select coalesce(sum(t.amount), 0) from WalletTransaction t where t.type = "
            + "com.itgig.domain.enums.TransactionType.PLATFORM_FEE")
    BigDecimal sumPlatformRevenue();

    @Query("select coalesce(sum(t.amount), 0) from WalletTransaction t where t.userId = :uid and t.type = "
            + "com.itgig.domain.enums.TransactionType.SETTLE_INCOME")
    BigDecimal sumUserIncome(Long uid);
}
