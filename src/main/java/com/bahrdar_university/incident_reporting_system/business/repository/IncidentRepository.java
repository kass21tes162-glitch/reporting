package com.bahrdar_university.incident_reporting_system.business.repository;

import com.bahrdar_university.incident_reporting_system.business.entity.Incident;
import com.bahrdar_university.incident_reporting_system.business.enums.IncidentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository extends JpaRepository<Incident, Long>, JpaSpecificationExecutor<Incident> {
    @Override
    @EntityGraph(attributePaths = {"category", "reporter", "assignedOfficer"})
    Page<Incident> findAll(Specification<Incident> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"category", "reporter", "assignedOfficer"})
    List<Incident> findAll(Specification<Incident> spec, org.springframework.data.domain.Sort sort);

    @Query("select i from Incident i join fetch i.category left join fetch i.reporter left join fetch i.assignedOfficer where i.id = :id")
    Optional<Incident> findWithDetailsById(@Param("id") Long id);

    @Query("select i from Incident i join fetch i.category left join fetch i.reporter left join fetch i.assignedOfficer where i.publicId = :publicId")
    Optional<Incident> findWithDetailsByPublicId(@Param("publicId") UUID publicId);

    long countByCategoryId(Long categoryId);

    long countByAssignedOfficerIdAndStatusIn(Long officerId, Collection<IncidentStatus> statuses);

    @Query("select i.createdAt from Incident i where i.createdAt >= :since")
    List<LocalDateTime> findCreatedAtSince(@Param("since") LocalDateTime since);

    @Query("select i.createdAt, i.closedAt from Incident i where i.closedAt is not null")
    List<Object[]> findClosedDurations();

    @Query("select i.assignedOfficer.id, i.status, count(i) from Incident i "
            + "where i.assignedOfficer is not null group by i.assignedOfficer.id, i.status")
    List<Object[]> countByOfficerAndStatus();

    /**
     * Atomically claims an incident for SLA resolution-breach notification.
     * In PostgreSQL READ COMMITTED, only one concurrent worker gets 1 row updated.
     */
    @Modifying(clearAutomatically = false, flushAutomatically = true)
    @Query("update Incident i set i.slaBreachNotifiedAt = :now, "
            + "i.slaEscalationNotifiedAt = coalesce(i.slaEscalationNotifiedAt, :now) "
            + "where i.id = :id and i.slaBreachNotifiedAt is null")
    int claimSlaBreachNotification(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * Atomically claims an incident for SLA escalation-due notification.
     * In PostgreSQL READ COMMITTED, only one concurrent worker gets 1 row updated.
     */
    @Modifying(clearAutomatically = false, flushAutomatically = true)
    @Query("update Incident i set i.slaEscalationNotifiedAt = :now "
            + "where i.id = :id and i.slaEscalationNotifiedAt is null and i.slaBreachNotifiedAt is null")
    int claimSlaEscalationNotification(@Param("id") Long id, @Param("now") LocalDateTime now);
}
