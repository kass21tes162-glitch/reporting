package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.dto.ResponderOpsDtos.*;
import com.bahrdar_university.incident_reporting_system.business.dto.SystemSettingsDtos.NotificationSettingsSnapshot;
import com.bahrdar_university.incident_reporting_system.business.entity.Incident;
import com.bahrdar_university.incident_reporting_system.business.entity.IncidentCategory;
import com.bahrdar_university.incident_reporting_system.business.entity.SlaNotificationHistory;
import com.bahrdar_university.incident_reporting_system.business.entity.SlaPolicy;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.IncidentStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Priority;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.exception.ApiException;
import com.bahrdar_university.incident_reporting_system.business.repository.CategoryRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.IncidentRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.IncidentSpecs;
import com.bahrdar_university.incident_reporting_system.business.repository.SlaNotificationHistoryRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.SlaPolicyRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IEmailNotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IEmailNotificationService.EmailDeliveryResult;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.INotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISlaPolicyService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISmsNotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISmsNotificationService.SmsDeliveryResult;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import com.bahrdar_university.incident_reporting_system.security.AccessPolicy;
import com.bahrdar_university.incident_reporting_system.security.CurrentUser;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class SlaPolicyService implements ISlaPolicyService {

    private static final Logger log = LoggerFactory.getLogger(SlaPolicyService.class);

    private final SlaPolicyRepository policies;
    private final CategoryRepository categories;
    private final IncidentRepository incidents;
    private final CurrentUser currentUser;
    private final IAuditLogService auditLog;
    private final INotificationService notifications;
    private final ISystemSettingsService systemSettings;
    private final SlaNotificationHistoryRepository slaHistory;
    private final UserRepository users;
    private final IEmailNotificationService emailService;
    private final ISmsNotificationService smsService;

    @Autowired
    public SlaPolicyService(
            SlaPolicyRepository policies,
            CategoryRepository categories,
            IncidentRepository incidents,
            CurrentUser currentUser,
            IAuditLogService auditLog,
            INotificationService notifications,
            ISystemSettingsService systemSettings,
            SlaNotificationHistoryRepository slaHistory,
            UserRepository users,
            @Autowired(required = false) IEmailNotificationService emailService,
            @Autowired(required = false) ISmsNotificationService smsService) {
        this.policies = policies;
        this.categories = categories;
        this.incidents = incidents;
        this.currentUser = currentUser;
        this.auditLog = auditLog;
        this.notifications = notifications;
        this.systemSettings = systemSettings;
        this.slaHistory = slaHistory;
        this.users = users;
        this.emailService = emailService;
        this.smsService = smsService;
    }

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
        NotificationSettingsSnapshot settings = systemSettings.getNotificationSettingsSnapshot();
        if (!settings.slaMonitorEnabled()) {
            log.debug("Automatic SLA monitoring skipped because SLA_MONITOR_ENABLED is disabled.");
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        List<Incident> openIncidents = incidents.findAll(
                IncidentSpecs.hasStatusIn(IncidentStatus.OPEN),
                Sort.by(Sort.Direction.ASC, "createdAt"));
        if (openIncidents.isEmpty()) {
            return 0;
        }

        List<User> activeAdmins = users.findByRoleAndAccountStatus(Role.ADMIN, AccountStatus.ACTIVE);
        int notifiedCount = 0;

        for (Incident incident : openIncidents) {
            Optional<SlaPolicy> policyOpt = resolvePolicy(incident);
            if (policyOpt.isEmpty()) {
                continue;
            }
            SlaPolicy policy = policyOpt.get();

            if (policy.isResolutionBreached(incident, now) && incident.getSlaBreachNotifiedAt() == null) {
                if (incidents.claimSlaBreachNotification(incident.getId(), now) == 0) {
                    continue;
                }
                incident.setSlaBreachNotifiedAt(now);
                if (incident.getSlaEscalationNotifiedAt() == null) {
                    incident.setSlaEscalationNotifiedAt(now);
                }
                String msg = "SLA resolution breached for " + incident.getReference()
                        + " (" + policy.getName() + ").";
                notifySlaStakeholders(incident, policy, SlaNotificationHistory.LEVEL_RESOLUTION_BREACHED,
                        msg, activeAdmins, settings, now);
                auditLog.record(null, "SLA_BREACHED", "INCIDENT",
                        incident.getPublicId().toString(), msg);
                notifiedCount++;
            } else if (policy.isEscalationDue(incident, now)
                    && incident.getSlaEscalationNotifiedAt() == null
                    && incident.getSlaBreachNotifiedAt() == null) {
                if (incidents.claimSlaEscalationNotification(incident.getId(), now) == 0) {
                    continue;
                }
                incident.setSlaEscalationNotifiedAt(now);
                String msg = "SLA escalation threshold reached for " + incident.getReference()
                        + " (" + policy.getName() + ").";
                notifySlaStakeholders(incident, policy, SlaNotificationHistory.LEVEL_ESCALATION_DUE,
                        msg, activeAdmins, settings, now);
                auditLog.record(null, "SLA_ESCALATION_DUE", "INCIDENT",
                        incident.getPublicId().toString(), msg);
                notifiedCount++;
            }
        }
        return notifiedCount;
    }

    private void notifySlaStakeholders(Incident incident,
                                       SlaPolicy policy,
                                       String escalationLevel,
                                       String message,
                                       List<User> activeAdmins,
                                       NotificationSettingsSnapshot settings,
                                       LocalDateTime now) {
        Map<Long, User> stakeholders = new LinkedHashMap<>();
        for (User admin : activeAdmins) {
            if (admin != null && admin.getId() != null) {
                stakeholders.putIfAbsent(admin.getId(), admin);
            }
        }
        User assigned = incident.getAssignedOfficer();
        if (assigned != null && assigned.getId() != null && assigned.isActive()) {
            stakeholders.putIfAbsent(assigned.getId(), assigned);
        }

        String emailBody = NotificationService.formatIncidentEmailBody(incident, message);

        for (User stakeholder : stakeholders.values()) {
            // 1. In-app notification (always emitted when SLA monitoring itself is enabled)
            dispatchInAppWithHistory(incident, policy, escalationLevel, stakeholder, message, now);

            // 2. Automatic SLA Email (only when SLA_EMAIL_ENABLED = true)
            if (settings.slaEmailEnabled()) {
                dispatchEmailWithHistory(incident, policy, escalationLevel, stakeholder, emailBody, now);
            }
        }

        // 3. Automatic SLA SMS for HIGH / CRITICAL incidents (only when SLA_SMS_ENABLED = true)
        if (settings.slaSmsEnabled() && isUrgentPriority(incident.getPriority()) && smsService != null) {
            Map<String, String> smsTargets = notifications.resolveUrgentSmsTargets(incident, null, false);
            for (Map.Entry<String, String> entry : smsTargets.entrySet()) {
                dispatchSmsWithHistory(incident, policy, escalationLevel, entry.getKey(), entry.getValue(), message, now);
            }
        }
    }

    private void dispatchInAppWithHistory(Incident incident,
                                          SlaPolicy policy,
                                          String escalationLevel,
                                          User recipient,
                                          String message,
                                          LocalDateTime now) {
        String recipientKey = "user:" + recipient.getId();
        int claimed = slaHistory.tryClaim(
                incident.getId(),
                policy.getId(),
                escalationLevel,
                SlaNotificationHistory.CHANNEL_IN_APP,
                recipientKey,
                truncate(recipient.getFullName(), 150),
                "Queued in-app SLA alert",
                now);
        if (claimed == 0) {
            return;
        }
        try {
            notifications.saveInAppOnly(recipient, incident, message);
            updateHistoryOutcome(incident.getId(), escalationLevel, SlaNotificationHistory.CHANNEL_IN_APP,
                    recipientKey, SlaNotificationHistory.STATUS_SENT, "In-app notification saved", now);
        } catch (Exception ex) {
            log.warn("Failed to save in-app SLA notification for {} ({}): {}",
                    recipientKey, incident.getReference(), ex.getMessage());
            updateHistoryOutcome(incident.getId(), escalationLevel, SlaNotificationHistory.CHANNEL_IN_APP,
                    recipientKey, SlaNotificationHistory.STATUS_FAILED, ex.getMessage(), null);
        }
    }

    private void dispatchEmailWithHistory(Incident incident,
                                          SlaPolicy policy,
                                          String escalationLevel,
                                          User recipient,
                                          String emailBody,
                                          LocalDateTime now) {
        if (emailService == null || recipient.getEmail() == null || recipient.getEmail().isBlank()) {
            return;
        }
        String emailKey = recipient.getEmail().trim().toLowerCase(Locale.ROOT);
        int claimed = slaHistory.tryClaim(
                incident.getId(),
                policy.getId(),
                escalationLevel,
                SlaNotificationHistory.CHANNEL_EMAIL,
                truncate(emailKey, 200),
                truncate(recipient.getFullName(), 150),
                "Queued automatic SLA email",
                now);
        if (claimed == 0) {
            return;
        }
        try {
            EmailDeliveryResult result = emailService.sendIncidentAlertSync(
                    recipient.getEmail().trim(),
                    recipient.getFullName(),
                    incident.getReference(),
                    emailBody);
            boolean sent = result != null && result.sent();
            String status = sent
                    ? SlaNotificationHistory.STATUS_SENT
                    : (result != null && result.status() != null ? result.status() : SlaNotificationHistory.STATUS_FAILED);
            String detail = result != null ? result.message() : "No delivery result returned.";
            updateHistoryOutcome(incident.getId(), escalationLevel, SlaNotificationHistory.CHANNEL_EMAIL,
                    truncate(emailKey, 200), status, detail, sent ? now : null);
        } catch (Exception ex) {
            log.warn("Automatic SLA email dispatch failed for {} ({}): {}",
                    emailKey, incident.getReference(), ex.getMessage());
            updateHistoryOutcome(incident.getId(), escalationLevel, SlaNotificationHistory.CHANNEL_EMAIL,
                    truncate(emailKey, 200), SlaNotificationHistory.STATUS_FAILED, ex.getMessage(), null);
        }
    }

    private void dispatchSmsWithHistory(Incident incident,
                                        SlaPolicy policy,
                                        String escalationLevel,
                                        String phone,
                                        String recipientName,
                                        String message,
                                        LocalDateTime now) {
        if (phone == null || phone.isBlank()) {
            return;
        }
        String phoneKey = truncate(phone.trim(), 200);
        int claimed = slaHistory.tryClaim(
                incident.getId(),
                policy.getId(),
                escalationLevel,
                SlaNotificationHistory.CHANNEL_SMS,
                phoneKey,
                truncate(recipientName, 150),
                "Queued automatic SLA SMS",
                now);
        if (claimed == 0) {
            return;
        }
        try {
            SmsDeliveryResult result = smsService.sendSmsSync(
                    phone.trim(),
                    recipientName,
                    incident.getReference(),
                    message);
            boolean sent = result != null && result.sent();
            String status = sent
                    ? SlaNotificationHistory.STATUS_SENT
                    : (result != null && result.status() != null ? result.status() : SlaNotificationHistory.STATUS_FAILED);
            String detail = result != null ? result.message() : "No delivery result returned.";
            updateHistoryOutcome(incident.getId(), escalationLevel, SlaNotificationHistory.CHANNEL_SMS,
                    phoneKey, status, detail, sent ? now : null);
        } catch (Exception ex) {
            log.warn("Automatic SLA SMS dispatch failed for {} ({}): {}",
                    phoneKey, incident.getReference(), ex.getMessage());
            updateHistoryOutcome(incident.getId(), escalationLevel, SlaNotificationHistory.CHANNEL_SMS,
                    phoneKey, SlaNotificationHistory.STATUS_FAILED, ex.getMessage(), null);
        }
    }

    private void updateHistoryOutcome(Long incidentId,
                                      String escalationLevel,
                                      String channel,
                                      String recipient,
                                      String status,
                                      String detail,
                                      LocalDateTime sentAt) {
        slaHistory.findByIncidentIdAndEscalationLevelAndChannelAndRecipient(
                incidentId, escalationLevel, channel, recipient).ifPresent(row -> {
            row.setStatus(truncate(status, 20));
            row.setDetail(truncate(detail, 500));
            row.setSentAt(sentAt);
            slaHistory.save(row);
        });
    }

    private static boolean isUrgentPriority(Priority priority) {
        return priority == Priority.HIGH || priority == Priority.CRITICAL;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max - 3) + "..." : value;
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
