package com.itgig.repository;

import com.itgig.domain.entity.Dispute;
import com.itgig.domain.enums.DisputeStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface DisputeRepository extends JpaRepository<Dispute, Long>, JpaSpecificationExecutor<Dispute> {

    List<Dispute> findByProjectId(Long projectId);

    Optional<Dispute> findFirstByProjectIdAndStatusOrderByIdDesc(Long projectId, DisputeStatus status);

    long countByStatus(DisputeStatus status);
}
