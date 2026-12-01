package com.itgig.repository;

import com.itgig.domain.entity.RechargeOrder;
import com.itgig.domain.enums.RechargeOrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface RechargeOrderRepository extends JpaRepository<RechargeOrder, Long>,
        JpaSpecificationExecutor<RechargeOrder> {

    Optional<RechargeOrder> findByOrderNo(String orderNo);

    @Query("select coalesce(sum(r.points), 0) from RechargeOrder r where r.status = :status")
    BigDecimal sumPointsByStatus(@Param("status") RechargeOrderStatus status);
}
