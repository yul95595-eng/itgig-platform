package com.itgig.repository;

import com.itgig.domain.entity.Requirement;
import com.itgig.domain.enums.RequirementStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RequirementRepository extends JpaRepository<Requirement, Long>, JpaSpecificationExecutor<Requirement> {

    long countByStatus(RequirementStatus status);

    long countByClientId(Long clientId);

    List<Requirement> findByClientId(Long clientId);

    /** 管理后台分类分布 */
    @Query("select r.category, count(r) from Requirement r group by r.category")
    List<Object[]> countGroupByCategory();
}
