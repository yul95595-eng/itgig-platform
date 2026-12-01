package com.itgig.repository;

import com.itgig.domain.entity.WithdrawalRequest;
import com.itgig.domain.enums.WithdrawStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;

public interface WithdrawalRequestRepository
        extends JpaRepository<WithdrawalRequest, Long>, JpaSpecificationExecutor<WithdrawalRequest> {

    long countByUserId(Long userId);

    List<WithdrawalRequest> findByUserIdOrderByIdDesc(Long userId);

    /** §6.7 GET /api/wallet/withdrawals 分页形态 */
    Page<WithdrawalRequest> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    long countByStatus(WithdrawStatus status);

    /** 管理看板：待审核提现总额 */
    @Query("select coalesce(sum(w.amount), 0) from WithdrawalRequest w where w.status = "
            + "com.itgig.domain.enums.WithdrawStatus.PENDING")
    BigDecimal sumPendingAmount();
}
