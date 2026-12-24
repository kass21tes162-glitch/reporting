package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.entity.Incident;
import com.bahrdar_university.incident_reporting_system.business.entity.IncidentCategory;
import com.bahrdar_university.incident_reporting_system.business.entity.Notification;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.IncidentStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Priority;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.repository.NotificationRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.ResponderShiftRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IEmailNotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISmsNotificationService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock private NotificationRepository notifications;
    @Mock private UserRepository users;
    @Mock private IEmailNotificationService emailService;
    @Mock private ISmsNotificationService smsService;
    @Mock private ResponderShiftRepository shifts;
    @Mock private ISystemSettingsService systemSettings;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(
                notifications, users, emailService, smsService, shifts, systemSettings, "+251582200001");
        org.mockito.Mockito.lenient().when(systemSettings.isSlaSmsEnabled()).thenReturn(true);
        org.mockito.Mockito.lenient().when(systemSettings.isSlaEmailEnabled()).thenReturn(true);
    }

    private static User user(Long id, Role role, String phone) {
        User u = new User();
        u.setId(id);
        u.setFullName(role.name() + " " + id);
        u.setEmail(role.name().toLowerCase() + id + "@bdu.edu.et");
        u.setRole(role);
        u.setAccountStatus(AccountStatus.ACTIVE);
        u.setPhone(phone);
        return u;
    }

    private static Incident incident(Long id, User reporter, User officer) {
        IncidentCategory cat = new IncidentCategory();
        cat.setId(1L);
        cat.setName("Fire or smoke concern");

        Incident i = new Incident();
        i.setId(id);
        i.setReporter(reporter);
        i.setAssignedOfficer(officer);
        i.setCategory(cat);
        i.setLocation("Main Library");
        i.setPriority(Priority.CRITICAL);
        i.setStatus(IncidentStatus.SUBMITTED);
        return i;
    }

    @Test
    void notifyUserSavesInAppAndDispatchesEmailWithIncidentContext() {
        User reporter = user(10L, Role.USER, "0911000010");
        Incident inc = incident(5L, reporter, null);

        service.notifyUser(reporter, inc, "[URGENT] Your report INC-000005 was received.");

        verify(notifications).save(any(Notification.class));
        verify(emailService).sendIncidentAlert(
                eq("user10@bdu.edu.et"),
                eq("USER 10"),
                eq("INC-000005"),
                contains("Reference: INC-000005"));
    }

    @Test
    void notifyUrgentSmsDispatchesOnlyToAdminsAssignedOfficerReporterAndFallbackDeduplicated() {
        User admin = user(1L, Role.ADMIN, "0911000001");
        User assignedOfficer = user(2L, Role.OFFICER, "0911000002");
        User unassignedOfficer = user(4L, Role.OFFICER, "0911000004");
        User reporter = user(10L, Role.USER, "0911000010");
        User duplicatePhoneAdmin = user(3L, Role.ADMIN, "0911 000 001");

        Incident inc = incident(12L, reporter, assignedOfficer);
        when(users.findByRoleAndAccountStatus(Role.ADMIN, AccountStatus.ACTIVE))
                .thenReturn(List.of(admin, duplicatePhoneAdmin));

        service.notifyUrgentIncidentSms(inc, null, true, "Fire reported at Main Library");

        verify(smsService, times(1)).sendUrgentIncidentSms("0911000001", "ADMIN 1", "INC-000012", "Fire reported at Main Library");
        verify(smsService).sendUrgentIncidentSms("0911000002", "OFFICER 2", "INC-000012", "Fire reported at Main Library");
        verify(smsService).sendUrgentIncidentSms("0911000010", "USER 10", "INC-000012", "Fire reported at Main Library");
        verify(smsService).sendUrgentIncidentSms("+251582200001", "Campus Emergency Desk", "INC-000012", "Fire reported at Main Library");
        verify(smsService, never()).sendUrgentIncidentSms(eq(unassignedOfficer.getPhone()), any(), any(), any());
        verify(users, never()).findByRoleAndAccountStatus(Role.OFFICER, AccountStatus.ACTIVE);
    }

    @Test
    void skipsAutomaticSmsWhenSmsSettingIsDisabled() {
        User admin = user(1L, Role.ADMIN, "0911000001");
        User reporter = user(10L, Role.USER, "0911000010");
        Incident inc = incident(15L, reporter, null);
        when(systemSettings.isSlaSmsEnabled()).thenReturn(false);

        service.notifyUrgentIncidentSms(inc, null, true, "Urgent fire report");
        service.notifyUserSms(admin, inc, "Direct alert");

        verify(smsService, never()).sendUrgentIncidentSms(any(), any(), any(), any());
        verify(users, never()).findByRoleAndAccountStatus(Role.ADMIN, AccountStatus.ACTIVE);
    }

    @Test
    void skipsAutomaticEmailWhenEmailSettingIsDisabledButKeepsInAppNotifications() {
        User admin = user(1L, Role.ADMIN, "0911000001");
        User reporter = user(10L, Role.USER, "0911000010");
        Incident inc = incident(16L, reporter, null);
        when(systemSettings.isSlaEmailEnabled()).thenReturn(false);
        when(users.findByRoleAndAccountStatus(Role.ADMIN, AccountStatus.ACTIVE)).thenReturn(List.of(admin));

        service.notifyUser(reporter, inc, "[URGENT] Update");
        service.notifyAdmins(inc, null, "[URGENT] New incident");

        verify(notifications, times(2)).save(any(Notification.class));
        verify(emailService, never()).sendIncidentAlert(any(), any(), any(), any());
    }
}
