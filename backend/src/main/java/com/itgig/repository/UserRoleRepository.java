package com.itgig.repository;

import com.itgig.domain.enums.Role;
import com.itgig.domain.entity.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface UserRoleRepository extends JpaRepository<UserRole, Long> {

    List<UserRole> findByUserId(Long userId);

    List<UserRole> findByUserIdIn(Collection<Long> userIds);

    boolean existsByUserIdAndRole(Long userId, Role role);

    long countByRole(Role role);
}
