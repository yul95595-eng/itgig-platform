package com.itgig.repository;

import com.itgig.domain.entity.Wallet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.Optional;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByUserId(Long userId);

    /** §11.5 AdminStatsView.totalPointsInCirculation：全体钱包 balance + frozen 之和（资源点） */
    @Query("select coalesce(sum(w.balance), 0) + coalesce(sum(w.frozenAmount), 0) from Wallet w")
    BigDecimal sumBalancePlusFrozen();
}
