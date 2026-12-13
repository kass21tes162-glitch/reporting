package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.dto.IncidentDtos.*;
import com.bahrdar_university.incident_reporting_system.business.entity.*;
import com.bahrdar_university.incident_reporting_system.business.enums.*;
import com.bahrdar_university.incident_reporting_system.business.exception.ApiException;
import com.bahrdar_university.incident_reporting_system.business.mapper.IncidentMapper;
import com.bahrdar_university.incident_reporting_system.business.model.ImageContent;
import com.bahrdar_university.incident_reporting_system.business.repository.*;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IImageStorageService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.INotificationService;
import com.bahrdar_university.incident_reporting_system.security.CurrentUser;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentServiceTest {

    @Mock private IncidentRepository incidents;
    @Mock private CategoryRepository categories;
    @Mock private UserRepository users;
    @Mock private IncidentImageRepository images;
    @Mock private IncidentAssignmentRepository assignments;
    @Mock private IncidentUpdateRepository updates;
    @Mock private INotificationService notifications;
    @Mock private IImageStorageService storage;

    private IncidentService service;

    @BeforeEach
    void setUp() {
        service = new IncidentService(
                incidents, categories, users, images, assignments, updates,
                notifications, storage, new IncidentMapper(), new CurrentUser(users));
    }

    private static User user(Long id, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName(role.name() + " " + id);
        u.setEmail(role.name().toLowerCase() + id + "@bahrdar.edu.et");
        u.setPasswordHash("hash");
        u.setRole(role);
        u.setAccountStatus(AccountStatus.ACTIVE);
        return u;
    }

    private static IncidentCategory category(Long id) {
        IncidentCategory c = new IncidentCategory();
        c.setId(id);
        c.setName("Facility damage");
        c.setActive(true);
        return c;
    }

    @Test
    void studentCanCreateIncidentAndRedactsPriorityInDetail() {
        User student = user(10L, Role.USER);
        UserPrincipal principal = new UserPrincipal(student);
        when(users.findById(10L)).thenReturn(Optional.of(student));
        when(categories.findById(1L)).thenReturn(Optional.of(category(1L)));
        when(storage.validate(null)).thenReturn(List.of());
        when(incidents.save(any(Incident.class))).thenAnswer(inv -> {
            Incident i = inv.getArgument(0);
            i.setId(42L);
            return i;
        });
        when(images.findByIncidentIdOrderByIdAsc(42L)).thenReturn(List.of());
        when(updates.findByIncidentIdAndVisibleToReporterTrueOrderByCreatedAtAscIdAsc(42L)).thenReturn(List.of());

        Detail detail = service.create(principal, new CreateRequest(
                1L, "Main Library", LocalDateTime.now().minusHours(1), "Broken window on second floor",
                11.5975, 37.3955), null);

        assertThat(detail.reference()).isEqualTo("INC-000042");
        assertThat(detail.status()).isEqualTo("SUBMITTED");
        assertThat(detail.priority()).isNull();
        assertThat(detail.latitude()).isEqualTo(11.5975);
        assertThat(detail.longitude()).isEqualTo(37.3955);
        verify(notifications).notifyUser(eq(student), any(Incident.class), contains("INC-000042"));
        verify(notifications).notifyAdmins(any(Incident.class), isNull(), contains("INC-000042"));

        assertThatThrownBy(() -> service.create(principal, new CreateRequest(
                1L, "Main Library", LocalDateTime.now().minusHours(1), "Broken window on second floor",
                11.5975, null), null))
                .isInstanceOf(ApiException.class)
                .hasMessage("Provide both latitude and longitude for Google Maps location.");
    }

    @Test
    void officerMustProvideNoteToResolveAndAdminClosesIncident() {
        User admin = user(1L, Role.ADMIN);
        User officer = user(2L, Role.OFFICER);
        User student = user(10L, Role.USER);

        Incident incident = new Incident();
        incident.setId(7L);
        incident.setReporter(student);
        incident.setCategory(category(1L));
        incident.setLocation("Dorm 3");
        incident.setIncidentDatetime(LocalDateTime.now().minusDays(1));
        incident.setDescription("Water pipe leak");
        incident.setStatus(IncidentStatus.IN_PROGRESS);
        incident.setAssignedOfficer(officer);

        UserPrincipal officerPrincipal = new UserPrincipal(officer);
        when(users.findById(2L)).thenReturn(Optional.of(officer));
        when(incidents.findWithDetailsByPublicId(incident.getPublicId())).thenReturn(Optional.of(incident));

        assertThatThrownBy(() -> service.changeStatus(officerPrincipal, incident.getPublicId(),
                new StatusChangeRequest(IncidentStatus.RESOLVED, "  ", true)))
                .isInstanceOf(ApiException.class)
                .hasMessage("Please add a note explaining this change.");

        when(incidents.save(incident)).thenReturn(incident);
        when(images.findByIncidentIdOrderByIdAsc(7L)).thenReturn(List.of());
        when(updates.findByIncidentIdOrderByCreatedAtAscIdAsc(7L)).thenReturn(List.of());
        when(assignments.findByIncidentIdOrderByAssignedAtDescIdDesc(7L)).thenReturn(List.of());

        Detail resolved = service.changeStatus(officerPrincipal, incident.getPublicId(),
                new StatusChangeRequest(IncidentStatus.RESOLVED, "Pipe repaired", true));
        assertThat(resolved.status()).isEqualTo("RESOLVED");

        UserPrincipal adminPrincipal = new UserPrincipal(admin);
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        Detail closed = service.changeStatus(adminPrincipal, incident.getPublicId(),
                new StatusChangeRequest(IncidentStatus.CLOSED, null, true));
        assertThat(closed.status()).isEqualTo("CLOSED");
        assertThat(incident.getClosedAt()).isNotNull();
    }

    @Test
    void loadImageReturnsOriginalFileNameAndExportNeutralizesFormulas() {
        User admin = user(1L, Role.ADMIN);
        User student = user(10L, Role.USER);
        UserPrincipal adminPrincipal = new UserPrincipal(admin);

        Incident incident = new Incident();
        incident.setId(9L);
        incident.setReporter(student);
        incident.setCategory(category(1L));
        incident.setLocation("=CMD|'calc'!A0");
        incident.setIncidentDatetime(LocalDateTime.of(2026, 12, 5, 4, 0));
        incident.setDescription("Test desc");
        incident.setCreatedAt(LocalDateTime.of(2026, 12, 5, 4, 5));

        IncidentImage img = new IncidentImage(incident, "uuid-123.png", "evidence-photo.png", "image/png", 123L);
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(incidents.findWithDetailsByPublicId(incident.getPublicId())).thenReturn(Optional.of(incident));
        when(images.findByPublicIdAndIncidentId(img.getPublicId(), 9L)).thenReturn(Optional.of(img));
        when(storage.load("uuid-123.png")).thenReturn(new ByteArrayResource(new byte[]{1, 2}));

        ImageContent content = service.loadImage(adminPrincipal, incident.getPublicId(), img.getPublicId());
        assertThat(content.fileName()).isEqualTo("evidence-photo.png");

        when(incidents.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(incident)));
        String csv = service.exportCsv(adminPrincipal, new Filter(null, null, null, null, null, null, null, null, null));
        assertThat(csv).contains("\"'=CMD|'calc'!A0\"");
    }

    @Test
    void urgentIncidentTriggersEmailAndSmsOnSubmitAndStatusChange() {
        User student = user(10L, Role.USER);
        User admin = user(1L, Role.ADMIN);
        UserPrincipal studentPrincipal = new UserPrincipal(student);
        UserPrincipal adminPrincipal = new UserPrincipal(admin);

        when(users.findById(10L)).thenReturn(Optional.of(student));
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(categories.findById(1L)).thenReturn(Optional.of(category(1L)));
        when(storage.validate(null)).thenReturn(List.of());

        Incident[] holder = new Incident[1];
        when(incidents.save(any(Incident.class))).thenAnswer(inv -> {
            Incident i = inv.getArgument(0);
            if (i.getId() == null) {
                i.setId(88L);
            }
            holder[0] = i;
            return i;
        });
        when(images.findByIncidentIdOrderByIdAsc(88L)).thenReturn(List.of());
        when(updates.findByIncidentIdAndVisibleToReporterTrueOrderByCreatedAtAscIdAsc(88L)).thenReturn(List.of());
        when(updates.findByIncidentIdOrderByCreatedAtAscIdAsc(88L)).thenReturn(List.of());
        when(assignments.findByIncidentIdOrderByAssignedAtDescIdDesc(88L)).thenReturn(List.of());

        Detail created = service.create(studentPrincipal, new CreateRequest(
                1L, "Engineering Labs", LocalDateTime.now().minusMinutes(5),
                "Electrical smoke in lab room 204", 11.5985, 37.3970, true), null);

        assertThat(created.urgent()).isTrue();
        assertThat(created.priority()).isNull();
        assertThat(holder[0].getPriority()).isEqualTo(Priority.CRITICAL);
        verify(notifications).notifyUser(eq(student), any(Incident.class), contains("[URGENT]"));
        verify(notifications).notifyAdmins(any(Incident.class), isNull(), contains("[URGENT]"));
        verify(notifications).notifyUrgentIncidentSms(any(Incident.class), isNull(), eq(true), contains("INC-000088"));

        when(incidents.findWithDetailsByPublicId(holder[0].getPublicId())).thenReturn(Optional.of(holder[0]));
        Detail reviewed = service.changeStatus(adminPrincipal, holder[0].getPublicId(),
                new StatusChangeRequest(IncidentStatus.UNDER_REVIEW, "Checking immediately", true));

        assertThat(reviewed.status()).isEqualTo("UNDER_REVIEW");
        verify(notifications).notifyAdmins(eq(holder[0]), eq(1L), contains("Under Review"));
        verify(notifications).notifyUrgentIncidentSms(eq(holder[0]), eq(1L), eq(true), contains("Submitted -> Under Review"));
    }
}
