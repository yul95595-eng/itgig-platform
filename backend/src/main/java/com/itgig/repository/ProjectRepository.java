package com.itgig.repository;

import com.itgig.domain.entity.Project;
import com.itgig.domain.enums.ProjectStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long>, JpaSpecificationExecutor<Project> {

    Optional<Project> findByProjectNo(String projectNo);

    Optional<Project> findByRequirementId(Long requirementId);

    Optional<Project> findByProposalId(Long proposalId);

    long countByStatus(ProjectStatus status);

    long countByClientId(Long clientId);

    long countByDeveloperId(Long developerId);

    long countByClientIdAndStatus(Long clientId, ProjectStatus status);

    long countByDeveloperIdAndStatus(Long developerId, ProjectStatus status);

    /** GMV：已托管及之后状态的项目托管金额合计（管理看板） */
    @Query("select coalesce(sum(p.escrowAmount), 0) from Project p where p.status in "
            + "(com.itgig.domain.enums.ProjectStatus.IN_PROGRESS, com.itgig.domain.enums.ProjectStatus.DELIVERED, "
            + "com.itgig.domain.enums.ProjectStatus.REVISION, com.itgig.domain.enums.ProjectStatus.COMPLETED, "
            + "com.itgig.domain.enums.ProjectStatus.DISPUTED)")
    BigDecimal sumGmv();

    /**
     * §5.2 超时自动验收扫描：状态仍为 DELIVERED 且最近一轮交付时间早于阈值的托管中项目。
     * deliveredAt 在每轮 submitDeliverable 时刷新，因此计时基准始终是「最新一轮交付」。
     * orderById 保证扫描顺序稳定（同一批次的放款次序可复现，便于测试与对账）。
     */
    List<Project> findByStatusAndDeliveredAtBeforeOrderByIdAsc(ProjectStatus status, LocalDateTime threshold);

    /** 自动验收开启时的候选总数（管理端展示「超时未验收项目数」） */
    long countByStatusAndDeliveredAtBefore(ProjectStatus status, LocalDateTime threshold);
}
