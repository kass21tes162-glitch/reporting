package com.bahrdar_university.incident_reporting_system.business.repository;

import com.bahrdar_university.incident_reporting_system.business.entity.SlaNotificationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SlaNotificationHistoryRepository extends JpaRepository<SlaNotificationHistory, Long> {

    Optional<SlaNotificationHistory> findByIncidentIdAndEscalationLevelAndChannelAndRecipient(
            Long incidentId, String escalationLevel, String channel, String recipient);

    List<SlaNotificationHistory> findByIncidentIdAndEscalationLevelOrderByCreatedAtAsc(
            Long incidentId, String escalationLevel);

    List<SlaNotificationHistory> findTop50ByOrderByCreatedAtDescIdDesc();

    /**
     * Atomically reserves a (incident, escalationLevel, channel, recipient) row in PostgreSQL.
     * Returns 1 if this worker claimed the row, or 0 if another transaction/run already created it.
     */
    @Modifying(clearAutomatically = false, flushAutomatically = true)
    @Query(value = """
            INSERT INTO sla_notification_history
                (incident_id, sla_policy_id, escalation_level, channel, recipient, recipient_name,
                 status, detail, attempts, sent_at, created_at, updated_at)
            VALUES
                (:incidentId, :slaPolicyId, :escalationLevel, :channel, :recipient, :recipientName,
                 'PENDING', :detail, 1, NULL, :now, :now)
            ON CONFLICT (incident_id, escalation_level, channel, recipient) DO NOTHING
            """, nativeQuery = true)
    int tryClaim(
            @Param("incidentId") Long incidentId,
            @Param("slaPolicyId") Long slaPolicyId,
            @Param("escalationLevel") String escalationLevel,
            @Param("channel") String channel,
            @Param("recipient") String recipient,
            @Param("recipientName") String recipientName,
            @Param("detail") String detail,
            @Param("now") LocalDateTime now);
}
