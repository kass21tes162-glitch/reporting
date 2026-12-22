package com.bahrdar_university.incident_reporting_system.business.repository;

import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByPublicId(UUID publicId);

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByGoogleSubject(String googleSubject);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    long countByAccountStatus(AccountStatus status);

    long countByRoleAndAccountStatus(Role role, AccountStatus status);

    List<User> findByRoleAndAccountStatusOrderByFullNameAsc(Role role, AccountStatus status);

    List<User> findByRoleAndAccountStatus(Role role, AccountStatus status);
}
