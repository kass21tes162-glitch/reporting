package com.bahrdar_university.incident_reporting_system.business.service.impl;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Detaches notifications and removes dependent incident child rows before deleting an incident.
 */
@Component
public class IncidentDeletionHelper {

    private static final List<String> CHILD_ENTITIES = List.of(
            "SlaNotificationHistory",
            "EvidenceNote",
            "IncidentComment",
            "IncidentEscalation",
            "IncidentFeedback",
            "IncidentWitness",
            "IncidentImage",
            "IncidentAssignment",
            "IncidentUpdate"
    );

    @PersistenceContext
    private EntityManager em;

    public void deleteIncidentGraph(Long incidentId) {
        em.flush();
        em.createQuery("update Notification n set n.incident = null where n.incident.id = :id")
                .setParameter("id", incidentId)
                .executeUpdate();
        for (String entity : CHILD_ENTITIES) {
            em.createQuery("delete from " + entity + " e where e.incident.id = :id")
                    .setParameter("id", incidentId)
                    .executeUpdate();
        }
        em.createQuery("delete from Incident i where i.id = :id")
                .setParameter("id", incidentId)
                .executeUpdate();
        em.clear();
    }
}
