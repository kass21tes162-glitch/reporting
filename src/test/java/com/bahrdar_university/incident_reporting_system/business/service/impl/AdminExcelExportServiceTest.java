package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.dto.IncidentDtos.Filter;
import com.bahrdar_university.incident_reporting_system.business.entity.*;
import com.bahrdar_university.incident_reporting_system.business.enums.*;
import com.bahrdar_university.incident_reporting_system.business.exception.ApiException;
import com.bahrdar_university.incident_reporting_system.business.repository.*;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import com.bahrdar_university.incident_reporting_system.security.CurrentUser;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminExcelExportServiceTest {

    @Mock private IncidentRepository incidents;
    @Mock private UserRepository users;
    @Mock private CategoryRepository categories;
    @Mock private EmergencyContactRepository emergencyContacts;
    @Mock private CampusLocationRepository campusLocations;
    @Mock private IncidentAssignmentRepository assignments;
    @Mock private IncidentUpdateRepository updates;
    @Mock private SafetyAnnouncementRepository announcements;
    @Mock private ResponderShiftRepository shifts;
    @Mock private SlaPolicyRepository slaPolicies;
    @Mock private AuditLogRepository auditLogs;
    @Mock private IAuditLogService auditLog;

    private AdminExcelExportService service;

    @BeforeEach
    void setUp() {
        service = new AdminExcelExportService(
                incidents, users, categories, emergencyContacts, campusLocations,
                assignments, updates, announcements, shifts, slaPolicies, auditLogs,
                new CurrentUser(users), auditLog);
    }

    @Test
    void rejectsNonAdminUsers() {
        User officer = new User();
        officer.setId(5L);
        officer.setEmail("officer@bdu.edu.et");
        officer.setFullName("Officer Five");
        officer.setPasswordHash("SECRET_HASH_SHOULD_FAIL");
        officer.setRole(Role.OFFICER);
        officer.setAccountStatus(AccountStatus.ACTIVE);
        when(users.findById(5L)).thenReturn(Optional.of(officer));

        assertThatThrownBy(() -> service.exportSystemWorkbook(new UserPrincipal(officer), null))
                .isInstanceOf(ApiException.class)
                .hasMessage("Only administrators can export system workbooks.");
    }

    @Test
    void exportsValidMultiSheetXlsxWithoutLeakingCredentials() throws Exception {
        User admin = new User();
        admin.setId(1L);
        admin.setEmail("admin@bdu.edu.et");
        admin.setFullName("Chief Admin");
        admin.setPasswordHash("SUPER_SECRET_BCRYPT_HASH_VALUE");
        admin.setRole(Role.ADMIN);
        admin.setAccountStatus(AccountStatus.ACTIVE);

        User student = new User();
        student.setId(10L);
        student.setEmail("student@bdu.edu.et");
        student.setFullName("Student Reporter");
        student.setPasswordHash("ANOTHER_SECRET_HASH_999");
        student.setRole(Role.USER);
        student.setJob(Job.STUDENT);
        student.setPhone("+251911223344");
        student.setAccountStatus(AccountStatus.ACTIVE);

        IncidentCategory cat = new IncidentCategory();
        cat.setId(1L);
        cat.setName("Security Breach");
        cat.setActive(true);

        Incident anonIncident = new Incident();
        anonIncident.setId(77L);
        anonIncident.setAnonymous(true);
        anonIncident.setReporter(null);
        anonIncident.setCategory(cat);
        anonIncident.setLocation("=SUM(A1:A2)");
        anonIncident.setDescription("Unidentified entry near gate");
        anonIncident.setIncidentDatetime(LocalDateTime.of(2026, 12, 10, 9, 30));
        anonIncident.setStatus(IncidentStatus.SUBMITTED);
        anonIncident.setPriority(Priority.HIGH);
        anonIncident.setCreatedAt(LocalDateTime.of(2026, 12, 10, 9, 35));
        anonIncident.setUpdatedAt(LocalDateTime.of(2026, 12, 10, 9, 35));

        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(incidents.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(anonIncident)));
        when(incidents.saveAll(anyList())).thenReturn(List.of(anonIncident));
        when(incidents.countByOfficerAndStatus()).thenReturn(List.of());
        when(users.findAll(any(Sort.class))).thenReturn(List.of(admin, student));
        when(categories.findAll(any(Sort.class))).thenReturn(List.of(cat));
        when(emergencyContacts.findAllByOrderByPriorityOrderAscNameAsc()).thenReturn(List.of());
        when(campusLocations.findAllByOrderByNameAsc()).thenReturn(List.of());
        when(assignments.findAllWithDetails()).thenReturn(List.of());
        when(updates.findAllWithDetails()).thenReturn(List.of());
        when(announcements.findAllWithDetails()).thenReturn(List.of());
        when(shifts.findAllWithDetails()).thenReturn(List.of());
        when(slaPolicies.findAllWithCategory()).thenReturn(List.of());
        when(auditLogs.findAllByOrderByCreatedAtDescIdDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        byte[] xlsx = service.exportSystemWorkbook(new UserPrincipal(admin),
                new Filter(null, null, null, null, null, null, null, null, null));
        assertThat(xlsx).isNotEmpty();

        Map<String, String> zipEntries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                zipEntries.put(entry.getName(), new String(zis.readAllBytes(), StandardCharsets.UTF_8));
            }
        }

        assertThat(zipEntries).containsKeys(
                "[Content_Types].xml", "xl/workbook.xml", "xl/styles.xml",
                "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "xl/worksheets/sheet3.xml");
        String workbookXml = zipEntries.get("xl/workbook.xml");
        assertThat(workbookXml)
                .contains("Summary")
                .contains("Incident Reports")
                .contains("Registered Users")
                .contains("Students &amp; Reporters")
                .contains("Security Officers")
                .contains("Administrators")
                .contains("Incident Categories")
                .contains("Departments &amp; Contacts")
                .contains("Assignments")
                .contains("Incident History")
                .contains("Announcements")
                .contains("Shifts &amp; SLA Policies")
                .contains("Audit Logs");

        String allXml = String.join("\n", zipEntries.values());
        assertThat(allXml)
                .contains("INC-000077")
                .contains("Anonymous")
                .contains("&apos;=SUM(A1:A2)")
                .doesNotContain("SUPER_SECRET_BCRYPT_HASH_VALUE")
                .doesNotContain("ANOTHER_SECRET_HASH_999");

        verify(auditLog).record(eq(admin), eq("SYSTEM_EXCEL_EXPORTED"), eq("SYSTEM"), isNull(), anyString());
    }
}
