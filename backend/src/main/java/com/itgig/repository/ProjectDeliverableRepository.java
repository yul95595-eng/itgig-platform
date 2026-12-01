package com.itgig.repository;

import com.itgig.domain.entity.ProjectDeliverable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectDeliverableRepository extends JpaRepository<ProjectDeliverable, Long> {

    List<ProjectDeliverable> findByProjectIdOrderByRoundAsc(Long projectId);

    List<ProjectDeliverable> findByProjectIdOrderByRoundDesc(Long projectId);
}
