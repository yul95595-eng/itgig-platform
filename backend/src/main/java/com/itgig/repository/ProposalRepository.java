package com.itgig.repository;

import com.itgig.domain.entity.Proposal;
import com.itgig.domain.enums.ProposalStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProposalRepository extends JpaRepository<Proposal, Long>, JpaSpecificationExecutor<Proposal> {

    /** 一人一标（§5.5）：由唯一约束 (requirement_id, developer_id) 兜底 */
    Optional<Proposal> findByRequirementIdAndDeveloperId(Long requirementId, Long developerId);

    List<Proposal> findByRequirementId(Long requirementId);

    List<Proposal> findByRequirementIdAndStatus(Long requirementId, ProposalStatus status);

    long countByDeveloperId(Long developerId);

    /** 有效投标数（撤回不计入 bidCount） */
    @Query("select count(p) from Proposal p where p.requirementId = :rid and p.status <> :withdrawn")
    long countActiveBids(@Param("rid") Long requirementId, @Param("withdrawn") ProposalStatus withdrawn);
}
