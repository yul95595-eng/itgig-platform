package com.itgig.repository;

import com.itgig.domain.enums.RealnameStatus;
import com.itgig.domain.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    List<User> findByRealnameStatus(RealnameStatus status);

    /** 管理后台看板：按角色统计用户数（§6.10） */
    @Query("select count(distinct u.id) from User u join u.roleRecords r where r.role = :role")
    long countByRole(@Param("role") com.itgig.domain.enums.Role role);

    /** 分类分布/评分榜辅助：全部开发者（含 CLIENT 双修账号中的 DEVELOPER） */
    @Query("select distinct u from User u join u.roleRecords r where r.role = com.itgig.domain.enums.Role.DEVELOPER")
    List<User> findAllDevelopers();

    @Query("select coalesce(sum(u.totalEarned), 0) from User u")
    BigDecimal sumTotalEarned();
}
