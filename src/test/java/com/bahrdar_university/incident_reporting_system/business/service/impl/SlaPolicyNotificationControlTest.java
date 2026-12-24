package com.bahrdar_university.incident_reporting_system.business.service.impl;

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
import com.bahrdar_university.incident_reporting_system.business.repository.CategoryRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.IncidentRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.SlaNotificationHistoryRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.SlaPolicyRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IEmailNotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IEmailNotificationService.EmailDeliveryResult;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.INotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISmsNotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISmsNotificationService.SmsDeliveryResult;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import com.bahrdar_university.incident_reporting_system.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SlaPolicyNotificationControlTest {

    @Mock private SlaPolicyRepository policies;
    @Mock private CategoryRepository categories;
    @Mock private IncidentRepository incidents;
    @Mock private IAuditLogService auditLog;
    @Mock private INotificationService notifications;
    @Mock private ISystemSettingsService systemSettings;
    @Mock private SlaNotificationHistoryRepository slaHistory;
    @Mock private UserRepository users;
    @Mock private IEmailNotificationService emailService;
    @Mock private ISmsNotificationService smsService;

    private SlaPolicyService service;
    private User admin;
    private User officer;
    private Incident criticalIncident;
    private SlaPolicy criticalPolicy;

    @BeforeEach
    void setUp() {
        CurrentUser currentUser = new CurrentUser(users);
        service = new SlaPolicyService(
                policies, categories, incidents, currentUser, auditLog,
                notifications, systemSettings, slaHistory, users, emailService, smsService);

        admin = new User();
        admin.setId(1L);
        admin.setFullName("Campus Admin");
        admin.setEmail("admin@bdu.edu.et");
        admin.setPhone("+251911000001");
        admin.setRole(Role.ADMIN);
        admin.setAccountStatus(AccountStatus.ACTIVE);

        officer = new User();
        officer.setId(2L);
        officer.setFullName("Duty Officer");
        officer.setEmail("officer@bdu.edu.et");
        officer.setPhone("+251911000002");
        officer.setRole(Role.OFFICER);
        officer.setAccountStatus(AccountStatus.ACTIVE);

        IncidentCategory category = new IncidentCategory();
        category.setId(10L);
        category.setName("Fire or smoke concern");

        criticalIncident = new Incident();
        criticalIncident.setId(100L);
        criticalIncident.setCategory(category);
        criticalIncident.setLocation("Main Library");
        criticalIncident.setPriority(Priority.CRITICAL);
        criticalIncident.setStatus(IncidentStatus.ASSIGNED);
        criticalIncident.setAssignedOfficer(officer);
        criticalIncident.setCreatedAt(LocalDateTime.now().minusHours(12));

        criticalPolicy = new SlaPolicy();
        criticalPolicy.setId(5L);
        criticalPolicy.setName("Critical SLA");
        criticalPolicy.setPriority(Priority.CRITICAL);
        criticalPolicy.setResponseTargetMinutes(15);
        criticalPolicy.setEscalationMinutes(60);
        criticalPolicy.setResolutionTargetMinutes(120);
        criticalPolicy.setActive(true);

        lenient().when(incidents.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(criticalIncident));
        lenient().when(policies.findActiveForPriority(Priority.CRITICAL))
                .thenReturn(List.of(criticalPolicy));
        lenient().when(users.findByRoleAndAccountStatus(Role.ADMIN, AccountStatus.ACTIVE))
                .thenReturn(List.of(admin));
        lenient().when(notifications.resolveUrgentSmsTargets(criticalIncident, null, false))
                .thenReturn(Map.of("+251911000001", "Campus Admin", "+251911000002", "Duty Officer"));
        lenient().when(incidents.claimSlaBreachNotification(eq(100L), any(LocalDateTime.class)))
                .thenReturn(1);
        lenient().when(slaHistory.tryClaim(anyLong(), anyLong(), anyString(), anyString(),
                        anyString(), anyString(), anyString(), any(LocalDateTime.class)))
                .thenReturn(1);
    }

    @Test
    void skipsEverythingWhenSlaMonitorIsDisabled() {
        when(systemSettings.getNotificationSettingsSnapshot())
                .thenReturn(new NotificationSettingsSnapshot(false, true, true));

        int notified = service.checkAndNotifyBreaches();

        assertThat(notified).isZero();
        verifyNoInteractions(incidents, policies, notifications, emailService, smsService, slaHistory);
    }

    @Test
    void disablesAutomaticSlaSmsWithoutStoppingEmailOrInApp() {
        when(systemSettings.getNotificationSettingsSnapshot())
                .thenReturn(new NotificationSettingsSnapshot(true, false, true));
        when(emailService.sendIncidentAlertSync(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new EmailDeliveryResult(true, "SENT", "smtp", "x", "ok"));

        int notified = service.checkAndNotifyBreaches();

        assertThat(notified).isEqualTo(1);
        verify(notifications, times(2)).saveInAppOnly(any(User.class), eq(criticalIncident), anyString());
        verify(emailService, times(2)).sendIncidentAlertSync(anyString(), anyString(), eq("INC-000100"), anyString());
        verify(smsService, never()).sendSmsSync(anyString(), anyString(), anyString(), anyString());
        verify(notifications, never()).notifyUrgentIncidentSms(any(), any(), anyBoolean(), anyString());
    }

    @Test
    void disablesAutomaticSlaEmailWithoutStoppingSmsOrInApp() {
        when(systemSettings.getNotificationSettingsSnapshot())
                .thenReturn(new NotificationSettingsSnapshot(true, true, false));
        when(smsService.sendSmsSync(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new SmsDeliveryResult(true, "SENT", "twilio", "x", "ok"));

        int notified = service.checkAndNotifyBreaches();

        assertThat(notified).isEqualTo(1);
        verify(notifications, times(2)).saveInAppOnly(any(User.class), eq(criticalIncident), anyString());
        verify(notifications, never()).notifyUser(any(), any(), anyString());
        verify(emailService, never()).sendIncidentAlertSync(anyString(), anyString(), anyString(), anyString());
        verify(smsService, times(2)).sendSmsSync(anyString(), anyString(), eq("INC-000100"), anyString());
    }

    @Test
    void failedProviderResponsesAreNeverRecordedAsSent() {
        SlaNotificationHistory adminEmailRow = new SlaNotificationHistory();
        SlaNotificationHistory adminSmsRow = new SlaNotificationHistory();
        when(systemSettings.getNotificationSettingsSnapshot())
                .thenReturn(new NotificationSettingsSnapshot(true, true, true));
        when(emailService.sendIncidentAlertSync(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new EmailDeliveryResult(false, "FAILED", "smtp", "admin@bdu.edu.et", "SMTP timeout"));
        when(smsService.sendSmsSync(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new SmsDeliveryResult(false, "FAILED", "twilio", "+251911000001", "HTTP 503"));
        lenient().when(slaHistory.findByIncidentIdAndEscalationLevelAndChannelAndRecipient(
                100L, SlaNotificationHistory.LEVEL_RESOLUTION_BREACHED,
                SlaNotificationHistory.CHANNEL_EMAIL, "admin@bdu.edu.et"))
                .thenReturn(Optional.of(adminEmailRow));
        lenient().when(slaHistory.findByIncidentIdAndEscalationLevelAndChannelAndRecipient(
                100L, SlaNotificationHistory.LEVEL_RESOLUTION_BREACHED,
                SlaNotificationHistory.CHANNEL_SMS, "+251911000001"))
                .thenReturn(Optional.of(adminSmsRow));

        int notified = service.checkAndNotifyBreaches();

        assertThat(notified).isEqualTo(1);
        assertThat(adminEmailRow.getStatus()).isEqualTo(SlaNotificationHistory.STATUS_FAILED);
        assertThat(adminEmailRow.getSentAt()).isNull();
        assertThat(adminEmailRow.getDetail()).contains("SMTP timeout");

        assertThat(adminSmsRow.getStatus()).isEqualTo(SlaNotificationHistory.STATUS_FAILED);
        assertThat(adminSmsRow.getSentAt()).isNull();
        assertThat(adminSmsRow.getDetail()).contains("HTTP 503");
    }

    @Test
    void concurrentDuplicateClaimSkipsNotificationDispatch() {
        when(systemSettings.getNotificationSettingsSnapshot())
                .thenReturn(new NotificationSettingsSnapshot(true, true, true));
        when(incidents.claimSlaBreachNotification(eq(100L), any(LocalDateTime.class)))
                .thenReturn(0);

        int notified = service.checkAndNotifyBreaches();

        assertThat(notified).isZero();
        verifyNoInteractions(notifications, emailService, smsService, slaHistory, auditLog);
    }

    @Test
    void alreadyClaimedHistoryRowSkipsDuplicateChannelSend() {
        when(systemSettings.getNotificationSettingsSnapshot())
                .thenReturn(new NotificationSettingsSnapshot(true, true, true));
        // Simulate DB unique constraint returning 0 rows claimed on retry/concurrent worker
        when(slaHistory.tryClaim(anyLong(), anyLong(), anyString(), eq(SlaNotificationHistory.CHANNEL_EMAIL),
                anyString(), anyString(), anyString(), any(LocalDateTime.class)))
                .thenReturn(0);
        when(slaHistory.tryClaim(anyLong(), anyLong(), anyString(), eq(SlaNotificationHistory.CHANNEL_SMS),
                anyString(), anyString(), anyString(), any(LocalDateTime.class)))
                .thenReturn(0);

        int notified = service.checkAndNotifyBreaches();

        assertThat(notified).isEqualTo(1);
        verify(emailService, never()).sendIncidentAlertSync(anyString(), anyString(), anyString(), anyString());
        verify(smsService, never()).sendSmsSync(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void reEnablingSlaMonitorProcessesPreviouslySkippedIncident() {
        when(systemSettings.getNotificationSettingsSnapshot())
                .thenReturn(
                        new NotificationSettingsSnapshot(false, true, true),
                        new NotificationSettingsSnapshot(true, true, true));
        when(emailService.sendIncidentAlertSync(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new EmailDeliveryResult(true, "SENT", "smtp", "x", "ok"));
        when(smsService.sendSmsSync(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new SmsDeliveryResult(true, "SENT", "twilio", "x", "ok"));

        assertThat(service.checkAndNotifyBreaches()).isZero();
        assertThat(service.checkAndNotifyBreaches()).isEqualTo(1);

        ArgumentCaptor<String> refCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(2)).sendIncidentAlertSync(anyString(), anyString(), refCaptor.capture(), anyString());
        assertThat(refCaptor.getAllValues()).containsOnly("INC-000100");
    }
}
