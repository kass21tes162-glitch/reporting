package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.dto.ResponderOpsDtos.*;
import com.bahrdar_university.incident_reporting_system.business.entity.Incident;
import com.bahrdar_university.incident_reporting_system.business.entity.IncidentCategory;
import com.bahrdar_university.incident_reporting_system.business.entity.SlaPolicy;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.IncidentStatus;
import com.bahrdar_university.incident_reporting_system.business.exception.ApiException;
import com.bahrdar_university.incident_reporting_system.business.repository.CategoryRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.IncidentRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.IncidentSpecs;
import com.bahrdar_university.incident_reporting_system.business.repository.SlaPolicyRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.INotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISlaPolicyService;
import com.bahrdar_university.incident_reporting_system.security.AccessPolicy;
import com.bahrdar_university.incident_reporting_system.security.CurrentUser;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@AllArgsConstructor
@Service
public class SlaPolicyService implements ISlaPolicyService {

    private final SlaPolicyRepository policies;
    private final CategoryRepository categories;
    private final IncidentRepository incidents;
    private final CurrentUser currentUser;
    private final IAuditLogService auditLog;
    private final INotificationService notifications;

    @Override
    @Transactional(readOnly = true)
    public List<SlaPolicyDto> listAll() {
        return policies.findAllWithCategory().stream()
                .map(SlaPolicyDto::from)
                .toList();
    }

    @Override
    @Transactional
    public SlaPolicyDto create(UserPrincipal principal, SlaPolicyRequest req) {
        User admin = currentUser.load(principal);
        AccessPolicy.requireAdmin(admin, "Only administrators can manage SLA policies.");
        validateTargets(req);

        String name = req.name().trim();
        if (policies.existsByNameIgnoreCase(name)) {
            throw ApiException.conflict("An SLA policy with this name already exists.");
        }

        SlaPolicy policy = new SlaPolicy();
        applyFields(policy, name, req);
        policy.setActive(req.active() == null || req.active());
        SlaPolicy saved = policies.save(policy);
        auditLog.record(admin, "SLA_POLICY_CREATED", "SLA_POLICY",
                saved.getPublicId().toString(), "Created SLA policy " + saved.getName());
        return SlaPolicyDto.from(saved);
    }

    @Override
    @Transactional
    public SlaPolicyDto update(UserPrincipal principal, UUID id, SlaPolicyRequest req) {
        User admin = currentUser.load(principal);
        AccessPolicy.requireAdmin(admin, "Only administrators can manage SLA policies.");
        validateTargets(req);

        SlaPolicy policy = policies.findByPublicId(id)
                .orElseThrow(() -> ApiException.notFound("SLA policy not found."));
        String name = req.name().trim();
        if (policies.existsByNameIgnoreCaseAndIdNot(name, policy.getId())) {
            throw ApiException.conflict("An SLA policy with this name already exists.");
        }
        applyFields(policy, name, req);
        if (req.active() != null) {
            policy.setActive(req.active());
        }
        SlaPolicy saved = policies.save(policy);
        auditLog.record(admin, "SLA_POLICY_UPDATED", "SLA_POLICY",
                saved.getPublicId().toString(), "Updated SLA policy " + saved.getName());
        return SlaPolicyDto.from(saved);
    }

    @Override
    @Transactional
    public void delete(UserPrincipal principal, UUID id) {
        User admin = currentUser.load(principal);
        AccessPolicy.requireAdmin(admin, "Only administrators can delete SLA policies.");
        SlaPolicy policy = policies.findByPublicId(id)
                .orElseThrow(() -> ApiException.notFound("SLA policy not found."));
        policies.delete(policy);
        auditLog.record(admin, "SLA_POLICY_DELETED", "SLA_POLICY",
                policy.getPublicId().toString(), "Deleted SLA policy " + policy.getName());
    }

    @Override
    @Transactional(readOnly = true)
    public IncidentSlaStatusDto evaluateIncident(UserPrincipal principal, UUID incidentId) {
        User viewer = currentUser.load(principal);
        AccessPolicy.requireStaff(viewer, "Only staff can inspect SLA compliance.");
        Incident incident = incidents.findWithDetailsByPublicId(incidentId)
                .orElseThrow(() -> ApiException.notFound("Incident not found."));
        AccessPolicy.requireVisibleIncident(viewer, incident);
        SlaPolicy policy = resolvePolicy(incident)
                .orElseThrow(() -> ApiException.notFound("No active SLA policy applies to this incident."));
        return toStatus(incident, policy, LocalDateTime.now());
    }

    @Override
    @Transactional(readOnly = true)
    public List<IncidentSlaStatusDto> findBreachedIncidents() {
        LocalDateTime now = LocalDateTime.now();
        List<Incident> openIncidents = incidents.findAll(
                IncidentSpecs.hasStatusIn(IncidentStatus.OPEN),
                Sort.by(Sort.Direction.ASC, "createdAt"));

        return openIncidents.stream()
                .map(i -> resolvePolicy(i)
                        .filter(p -> p.isResolutionBreached(i, now) || p.isEscalationDue(i, now))
                        .map(p -> toStatus(i, p, now)))
                .flatMap(Optional::stream)
                .toList();
    }

    @Override
    @Transactional
    public int checkAndNotifyBreaches() {
        LocalDateTime now = LocalDateTime.now();
        List<Incident> openIncidents = incidents.findAll(
                IncidentSpecs.hasStatusIn(IncidentStatus.OPEN),
                Sort.by(Sort.Direction.ASC, "createdAt"));

        int notifiedCount = 0;
        for (Incident incident : openIncidents) {
            Optional<SlaPolicy> policyOpt = resolvePolicy(incident);
            if (policyOpt.isEmpty()) {
                continue;
            }
            SlaPolicy policy = policyOpt.get();
            if (policy.isResolutionBreached(incident, now) && incident.getSlaBreachNotifiedAt() == null) {
                incident.setSlaBreachNotifiedAt(now);
                if (incident.getSlaEscalationNotifiedAt() == null) {
                    incident.setSlaEscalationNotifiedAt(now);
                }
                incidents.save(incident);
                String msg = "SLA resolution breached for " + incident.getReference()
                        + " (" + policy.getName() + ").";
                notifySlaStakeholders(incident, msg);
                auditLog.record(null, "SLA_BREACHED", "INCIDENT",
                        incident.getPublicId().toString(), msg);
                notifiedCount++;
            } else if (policy.isEscalationDue(incident, now)
                    && incident.getSlaEscalationNotifiedAt() == null
                    && incident.getSlaBreachNotifiedAt() == null) {
                incident.setSlaEscalationNotifiedAt(now);
                incidents.save(incident);
                String msg = "SLA escalation threshold reached for " + incident.getReference()
                        + " (" + policy.getName() + ").";
                notifySlaStakeholders(incident, msg);
                auditLog.record(null, "SLA_ESCALATION_DUE", "INCIDENT",
                        incident.getPublicId().toString(), msg);
                notifiedCount++;
            }
        }
        return notifiedCount;
    }

    private void notifySlaStakeholders(Incident incident, String message) {
        notifications.notifyAdmins(incident, null, message);
        if (incident.getAssignedOfficer() != null) {
            notifications.notifyUser(incident.getAssignedOfficer(), incident, message);
        }
        if (incident.getPriority() == com.bahrdar_university.incident_reporting_system.business.enums.Priority.HIGH
                || incident.getPriority() == com.bahrdar_university.incident_reporting_system.business.enums.Priority.CRITICAL) {
            notifications.notifyUrgentIncidentSms(incident, null, false, message);
        }
    }

    private Optional<SlaPolicy> resolvePolicy(Incident incident) {
        List<SlaPolicy> candidates = policies.findActiveForPriority(incident.getPriority());
        for (SlaPolicy p : candidates) {
            if (p.getCategory() != null && p.getCategory().getId().equals(incident.getCategory().getId())) {
                return Optional.of(p);
            }
        }
        return candidates.stream().filter(p -> p.getCategory() == null).findFirst();
    }

    private static IncidentSlaStatusDto toStatus(Incident i, SlaPolicy p, LocalDateTime now) {
        return new IncidentSlaStatusDto(
                i.getPublicId(),
                i.getReference(),
                p.getName(),
                p.responseDeadline(i.getCreatedAt()),
                p.resolutionDeadline(i.getCreatedAt()),
                p.escalationDeadline(i.getCreatedAt()),
                p.isResolutionBreached(i, now),
                p.isEscalationDue(i, now));
    }

    private void applyFields(SlaPolicy policy, String name, SlaPolicyRequest req) {
        policy.setName(name);
        policy.setPriority(req.priority());
        policy.setResponseTargetMinutes(req.responseTargetMinutes());
        policy.setResolutionTargetMinutes(req.resolutionTargetMinutes());
        policy.setEscalationMinutes(req.escalationMinutes());
        if (req.categoryId() != null) {
            IncidentCategory category = categories.findById(req.categoryId())
                    .filter(IncidentCategory::isActive)
                    .orElseThrow(() -> ApiException.badRequest("The selected category is not available."));
            policy.setCategory(category);
        } else {
            policy.setCategory(null);
        }
    }

    private static void validateTargets(SlaPolicyRequest req) {
        if (req.responseTargetMinutes() > req.resolutionTargetMinutes()) {
            throw ApiException.badRequest("Response target cannot exceed resolution target.");
        }
        if (req.escalationMinutes() > req.resolutionTargetMinutes()) {
            throw ApiException.badRequest("Escalation threshold cannot exceed resolution target.");
        }
    }
}
