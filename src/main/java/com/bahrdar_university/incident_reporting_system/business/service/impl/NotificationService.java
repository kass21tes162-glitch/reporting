package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.dto.NotificationDtos.NotificationDto;
import com.bahrdar_university.incident_reporting_system.business.dto.NotificationDtos.UnreadCount;
import com.bahrdar_university.incident_reporting_system.business.dto.PageResponse;
import com.bahrdar_university.incident_reporting_system.business.entity.Incident;
import com.bahrdar_university.incident_reporting_system.business.entity.Notification;
import com.bahrdar_university.incident_reporting_system.business.entity.ResponderShift;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.exception.ApiException;
import com.bahrdar_university.incident_reporting_system.business.repository.NotificationRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.ResponderShiftRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IEmailNotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.INotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISmsNotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationService implements INotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final IEmailNotificationService emailService;
    private final ISmsNotificationService smsService;
    private final ResponderShiftRepository shifts;
    private final ISystemSettingsService systemSettings;
    private final List<String> fallbackSmsRecipients;

    public NotificationService(NotificationRepository notifications, UserRepository users) {
        this(notifications, users, null, null, null, null, "");
    }

    public NotificationService(NotificationRepository notifications, UserRepository users,
                               IEmailNotificationService emailService) {
        this(notifications, users, emailService, null, null, null, "");
    }

    public NotificationService(
            NotificationRepository notifications,
            UserRepository users,
            IEmailNotificationService emailService,
            ISmsNotificationService smsService,
            ResponderShiftRepository shifts,
            String alertRecipients) {
        this(notifications, users, emailService, smsService, shifts, null, alertRecipients);
    }

    @Autowired
    public NotificationService(
            NotificationRepository notifications,
            UserRepository users,
            @Autowired(required = false) IEmailNotificationService emailService,
            @Autowired(required = false) ISmsNotificationService smsService,
            @Autowired(required = false) ResponderShiftRepository shifts,
            @Autowired(required = false) ISystemSettingsService systemSettings,
            @Value("${ucsirs.sms.alert-recipients:}") String alertRecipients) {
        this.notifications = notifications;
        this.users = users;
        this.emailService = emailService;
        this.smsService = smsService;
        this.shifts = shifts;
        this.systemSettings = systemSettings;
        this.fallbackSmsRecipients = parseRecipients(alertRecipients);
    }

    /** Creates an in-app notification inside the caller's transaction and dispatches optional email after commit. */
    @Override
    public void notifyUser(User user, Incident incident, String message) {
        notifyUserInternal(user, incident, message, isAutoEmailEnabled());
    }

    private void notifyUserInternal(User user, Incident incident, String message, boolean emailEnabled) {
        if (user == null) {
            return;
        }
        String text = truncate(message, 500);
        notifications.save(new Notification(user, incident, text));
        if (!emailEnabled) {
            log.info("Automatic email alert skipped for {} ({}) because Automatic Email Notifications is disabled.",
                    user.getEmail(), incident != null ? incident.getReference() : "SYSTEM");
            return;
        }
        String emailBody = buildEmailBody(incident, message);
        dispatchAfterCommit(() -> {
            if (emailService != null) {
                emailService.sendIncidentAlert(
                        user.getEmail(),
                        user.getFullName(),
                        incident != null ? incident.getReference() : null,
                        emailBody);
            }
        });
    }

    /** Creates an in-app notification inside the caller's transaction without dispatching email or SMS. */
    @Override
    public void saveInAppOnly(User user, Incident incident, String message) {
        if (user == null || message == null || message.isBlank()) {
            return;
        }
        String text = truncate(message, 500);
        notifications.save(new Notification(user, incident, text));
    }

    /** Formats an email body with incident metadata (shared by non-SLA and SLA alert dispatchers). */
    public static String formatIncidentEmailBody(Incident incident, String message) {
        return buildEmailBody(incident, message);
    }

    /** Notifies every active administrator except the person who caused the event. */
    @Override
    public void notifyAdmins(Incident incident, Long excludeUserId, String message) {
        boolean emailEnabled = isAutoEmailEnabled();
        for (User admin : users.findByRoleAndAccountStatus(Role.ADMIN, AccountStatus.ACTIVE)) {
            if (!admin.getId().equals(excludeUserId)) {
                notifyUserInternal(admin, incident, message, emailEnabled);
            }
        }
    }

    /**
     * Dispatches urgent SMS notifications after commit strictly to:
     * active admins, the assigned officer (if assigned), optionally the incident's reporter,
     * and configured fallback admin/emergency numbers.
     */
    @Override
    public void notifyUrgentIncidentSms(Incident incident, Long excludeUserId, boolean includeReporter, String smsMessage) {
        if (smsService == null || incident == null || smsMessage == null || smsMessage.isBlank()) {
            return;
        }
        if (!isAutoSmsEnabled()) {
            log.info("Automatic SMS alert skipped for {} because Automatic SMS Notifications is disabled.",
                    incident.getReference());
            return;
        }
        Map<String, String> targets = resolveUrgentSmsTargets(incident, excludeUserId, includeReporter);
        if (targets.isEmpty()) {
            return;
        }

        String ref = incident.getReference();
        dispatchAfterCommit(() -> targets.forEach((phone, name) ->
                smsService.sendUrgentIncidentSms(phone, name, ref, smsMessage)));
    }

    @Override
    public Map<String, String> resolveUrgentSmsTargets(Incident incident, Long excludeUserId, boolean includeReporter) {
        if (incident == null) {
            return Map.of();
        }
        Map<String, String> targets = new LinkedHashMap<>();

        for (User admin : users.findByRoleAndAccountStatus(Role.ADMIN, AccountStatus.ACTIVE)) {
            if (!admin.getId().equals(excludeUserId)) {
                addPhoneTarget(targets, admin.getPhone(), admin.getFullName());
            }
        }

        User assigned = incident.getAssignedOfficer();
        if (assigned != null && assigned.isActive() && !assigned.getId().equals(excludeUserId)) {
            addPhoneTarget(targets, assigned.getPhone(), assigned.getFullName());
        }

        if (includeReporter && incident.getReporter() != null
                && !incident.getReporter().getId().equals(excludeUserId)) {
            addPhoneTarget(targets, incident.getReporter().getPhone(), incident.getReporter().getFullName());
        }

        for (String fallbackPhone : fallbackSmsRecipients) {
            addPhoneTarget(targets, fallbackPhone, "Campus Emergency Desk");
        }
        return targets;
    }

    @Override
    public void notifyUserSms(User user, Incident incident, String smsMessage) {
        if (smsService == null || user == null || user.getPhone() == null || user.getPhone().isBlank()
                || smsMessage == null || smsMessage.isBlank()) {
            return;
        }
        if (!isAutoSmsEnabled()) {
            log.info("Automatic user SMS skipped for {} ({}) because Automatic SMS Notifications is disabled.",
                    user.getPhone(), incident != null ? incident.getReference() : "SYSTEM");
            return;
        }
        String phone = user.getPhone().trim();
        String name = user.getFullName();
        String ref = incident != null ? incident.getReference() : null;
        dispatchAfterCommit(() -> smsService.sendUrgentIncidentSms(phone, name, ref, smsMessage));
    }

    private boolean isAutoSmsEnabled() {
        return systemSettings == null || systemSettings.isSlaSmsEnabled();
    }

    private boolean isAutoEmailEnabled() {
        return systemSettings == null || systemSettings.isSlaEmailEnabled();
    }

    private void dispatchAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private boolean addPhoneTarget(Map<String, String> targets, String phone, String name) {
        if (phone == null || phone.isBlank()) {
            return false;
        }
        String cleaned = phone.trim().replaceAll("[\\s()\\-]+", "");
        if (cleaned.isEmpty()) {
            return false;
        }
        String normalizedKey = smsService instanceof SmsNotificationService impl
                ? impl.normalizePhone(cleaned)
                : cleaned;
        if (normalizedKey == null) {
            return false;
        }
        targets.putIfAbsent(normalizedKey, name != null ? name : "Responder");
        return true;
    }

    private static List<String> parseRecipients(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
        }
        return out;
    }

    private static String buildEmailBody(Incident incident, String message) {
        if (incident == null) {
            return message;
        }
        StringBuilder sb = new StringBuilder(message);
        sb.append("\n\nIncident Summary:");
        sb.append("\n- Reference: ").append(incident.getReference());
        if (incident.getCategory() != null) {
            sb.append("\n- Category: ").append(incident.getCategory().getName());
        }
        if (incident.getLocation() != null) {
            sb.append("\n- Location: ").append(incident.getLocation());
        }
        if (incident.getStatus() != null) {
            sb.append("\n- Status: ").append(incident.getStatus().getLabel());
        }
        if (incident.getPriority() != null) {
            sb.append("\n- Priority: ").append(incident.getPriority().getLabel());
        }
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max - 3) + "..." : s;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> list(Long userId, boolean unreadOnly, int page, int size) {
        PageRequest pr = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        var result = unreadOnly
                ? notifications.findByUserIdAndReadFlagFalseOrderByCreatedAtDescIdDesc(userId, pr)
                : notifications.findByUserIdOrderByCreatedAtDescIdDesc(userId, pr);
        return PageResponse.of(result, NotificationDto::from);
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCount unreadCount(Long userId) {
        return new UnreadCount(notifications.countByUserIdAndReadFlagFalse(userId));
    }

    @Override
    @Transactional
    public NotificationDto markRead(Long userId, UUID notificationId) {
        Notification n = notifications.findByPublicIdAndUserId(notificationId, userId)
                .orElseThrow(() -> ApiException.notFound("Notification not found."));
        n.setReadFlag(true);
        return NotificationDto.from(notifications.save(n));
    }

    @Override
    @Transactional
    public int markAllRead(Long userId) {
        return notifications.markAllRead(userId);
    }

    @Override
    @Transactional
    public void delete(Long userId, UUID notificationId) {
        Notification n = notifications.findByPublicIdAndUserId(notificationId, userId)
                .orElseThrow(() -> ApiException.notFound("Notification not found."));
        notifications.delete(n);
    }

    @Override
    @Transactional
    public int deleteAll(Long userId) {
        return notifications.deleteAllByUserId(userId);
    }
}
