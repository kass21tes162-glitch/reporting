package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.dto.ResponderOpsDtos.*;
import com.bahrdar_university.incident_reporting_system.business.entity.SafetyAnnouncement;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.AnnouncementSeverity;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.repository.CampusLocationRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.SafetyAnnouncementRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import com.bahrdar_university.incident_reporting_system.security.CurrentUser;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SafetyAnnouncementServiceTest {

    @Mock private SafetyAnnouncementRepository announcements;
    @Mock private CampusLocationRepository locations;
    @Mock private UserRepository users;
    @Mock private IAuditLogService auditLog;

    private SafetyAnnouncementService service;

    @BeforeEach
    void setUp() {
        service = new SafetyAnnouncementService(announcements, locations, new CurrentUser(users), auditLog);
    }

    @Test
    void anonymousVisitorsOnlySeePublicActiveUnexpiredAnnouncements() {
        User admin = new User();
        admin.setId(1L);
        admin.setEmail("admin@bdu.edu.et");
        admin.setFullName("Admin");
        admin.setPasswordHash("x");
        admin.setRole(Role.ADMIN);
        admin.setAccountStatus(AccountStatus.ACTIVE);

        SafetyAnnouncement publicUrgent = new SafetyAnnouncement();
        publicUrgent.setTitle("Gate 2 Temporary Closure");
        publicUrgent.setMessage("Use Gate 1 due to maintenance.");
        publicUrgent.setSeverity(AnnouncementSeverity.URGENT);
        publicUrgent.setPublishedBy(admin);
        publicUrgent.setActive(true);
        publicUrgent.setTargetRole(null);
        publicUrgent.setExpiresAt(LocalDateTime.now().plusHours(4));

        SafetyAnnouncement adminOnly = new SafetyAnnouncement();
        adminOnly.setTitle("Internal Admin Briefing");
        adminOnly.setMessage("Confidential roster notice.");
        adminOnly.setSeverity(AnnouncementSeverity.INFO);
        adminOnly.setPublishedBy(admin);
        adminOnly.setActive(true);
        adminOnly.setTargetRole(Role.ADMIN);

        SafetyAnnouncement expired = new SafetyAnnouncement();
        expired.setTitle("Expired Notice");
        expired.setMessage("No longer valid.");
        expired.setSeverity(AnnouncementSeverity.WARNING);
        expired.setPublishedBy(admin);
        expired.setActive(true);
        expired.setTargetRole(null);
        expired.setExpiresAt(LocalDateTime.now().minusMinutes(5));

        when(announcements.findActiveWithDetails()).thenReturn(List.of(publicUrgent, adminOnly, expired));

        List<AnnouncementDto> publicList = service.visibleFor(null);
        assertThat(publicList).hasSize(1);
        assertThat(publicList.get(0).title()).isEqualTo("Gate 2 Temporary Closure");
        assertThat(publicList.get(0).severity()).isEqualTo("URGENT");

        when(users.findById(1L)).thenReturn(Optional.of(admin));

        List<AnnouncementDto> adminList = service.visibleFor(new UserPrincipal(admin));
        assertThat(adminList).extracting(AnnouncementDto::title)
                .containsExactly("Gate 2 Temporary Closure", "Internal Admin Briefing");
    }

    @Test
    void adminCanUnpublishAnnouncementWithoutExpiryError() {
        User admin = new User();
        admin.setId(1L);
        admin.setEmail("admin@bdu.edu.et");
        admin.setFullName("Admin");
        admin.setPasswordHash("x");
        admin.setRole(Role.ADMIN);
        admin.setAccountStatus(AccountStatus.ACTIVE);

        SafetyAnnouncement ann = new SafetyAnnouncement();
        ann.setTitle("Campus Drill");
        ann.setMessage("Safety drill at 14:00.");
        ann.setSeverity(AnnouncementSeverity.INFO);
        ann.setPublishedBy(admin);
        ann.setActive(true);

        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(announcements.findByPublicId(ann.getPublicId())).thenReturn(Optional.of(ann));
        when(announcements.save(ann)).thenReturn(ann);

        AnnouncementDto updated = service.update(new UserPrincipal(admin), ann.getPublicId(),
                new AnnouncementRequest("Campus Drill", "Safety drill completed.", AnnouncementSeverity.INFO, null, null, null, false));
        assertThat(updated.active()).isFalse();
    }
}
