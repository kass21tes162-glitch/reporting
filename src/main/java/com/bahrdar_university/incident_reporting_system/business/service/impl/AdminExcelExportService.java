package com.bahrdar_university.incident_reporting_system.business.service.impl;

import com.bahrdar_university.incident_reporting_system.business.dto.IncidentDtos.Filter;
import com.bahrdar_university.incident_reporting_system.business.entity.*;
import com.bahrdar_university.incident_reporting_system.business.enums.IncidentStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.repository.*;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAdminExcelExportService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import com.bahrdar_university.incident_reporting_system.business.util.XlsxWorkbookWriter;
import com.bahrdar_university.incident_reporting_system.security.AccessPolicy;
import com.bahrdar_university.incident_reporting_system.security.CurrentUser;
import com.bahrdar_university.incident_reporting_system.security.UserPrincipal;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates a multi-worksheet Excel (.xlsx) export of UCSIRS system data for administrators.
 * Sensitive credentials (password hashes, reset token hashes, device tokens, API keys) are strictly excluded.
 */
@AllArgsConstructor
@Service
public class AdminExcelExportService implements IAdminExcelExportService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int MAX_INCIDENTS = 20_000;
    private static final int MAX_AUDIT_LOGS = 5_000;

    private final IncidentRepository incidents;
    private final UserRepository users;
    private final CategoryRepository categories;
    private final EmergencyContactRepository emergencyContacts;
    private final CampusLocationRepository campusLocations;
    private final IncidentAssignmentRepository assignments;
    private final IncidentUpdateRepository updates;
    private final SafetyAnnouncementRepository announcements;
    private final ResponderShiftRepository shifts;
    private final SlaPolicyRepository slaPolicies;
    private final AuditLogRepository auditLogs;
    private final CurrentUser currentUser;
    private final IAuditLogService auditLog;

    @Override
    @Transactional
    public byte[] exportSystemWorkbook(UserPrincipal principal, Filter filter) {
        User admin = currentUser.load(principal);
        AccessPolicy.requireAdmin(admin, "Only administrators can export system workbooks.");

        Filter safeFilter = filter == null
                ? new Filter(null, null, null, null, null, null, null, null, null)
                : filter;
        LocalDateTime exportedAt = LocalDateTime.now();

        List<Incident> incidentList = incidents.findAll(buildIncidentSpec(safeFilter),
                PageRequest.of(0, MAX_INCIDENTS, sortFor(safeFilter.sort()))).getContent();
        for (Incident inc : incidentList) {
            inc.setExportedAt(exportedAt);
        }
        if (!incidentList.isEmpty()) {
            incidents.saveAll(incidentList);
        }

        List<User> allUsers = users.findAll(Sort.by(Sort.Direction.ASC, "role", "fullName", "id"));
        List<User> studentUsers = allUsers.stream().filter(u -> u.getRole() == Role.USER).toList();
        List<User> officerUsers = allUsers.stream().filter(u -> u.getRole() == Role.OFFICER).toList();
        List<User> adminUsers = allUsers.stream().filter(u -> u.getRole() == Role.ADMIN).toList();
        List<IncidentCategory> categoryList = categories.findAll(Sort.by(Sort.Direction.ASC, "name", "id"));
        List<EmergencyContact> contactList = emergencyContacts.findAllByOrderByPriorityOrderAscNameAsc();
        List<CampusLocation> locationList = campusLocations.findAllByOrderByNameAsc();
        List<IncidentAssignment> assignmentList = assignments.findAllWithDetails();
        List<IncidentUpdate> updateList = updates.findAllWithDetails();
        List<SafetyAnnouncement> announcementList = announcements.findAllWithDetails();
        List<ResponderShift> shiftList = shifts.findAllWithDetails();
        List<SlaPolicy> slaList = slaPolicies.findAllWithCategory();
        List<AuditLog> auditList = auditLogs.findAllByOrderByCreatedAtDescIdDesc(
                PageRequest.of(0, MAX_AUDIT_LOGS)).getContent();

        Map<Long, long[]> officerStats = computeOfficerStats();

        XlsxWorkbookWriter wb = new XlsxWorkbookWriter();

        writeSummarySheet(wb, admin, exportedAt, safeFilter, incidentList, allUsers, studentUsers, officerUsers,
                adminUsers, categoryList, contactList, locationList, assignmentList, updateList, announcementList,
                shiftList, slaList, auditList);
        writeIncidentsSheet(wb, incidentList);
        writeUsersSheet(wb, "Registered Users", allUsers);
        writeUsersSheet(wb, "Students & Reporters", studentUsers);
        writeOfficersSheet(wb, officerUsers, officerStats);
        writeUsersSheet(wb, "Administrators", adminUsers);
        writeCategoriesSheet(wb, categoryList);
        writeDepartmentsAndContactsSheet(wb, contactList, locationList);
        writeAssignmentsSheet(wb, assignmentList);
        writeHistorySheet(wb, updateList);
        writeOperationalSheet(wb, announcementList, shiftList, slaList, auditList);

        if (auditLog != null) {
            auditLog.record(admin, "SYSTEM_EXCEL_EXPORTED", "SYSTEM", null,
                    "Exported Excel (.xlsx) workbook with " + incidentList.size() + " incident(s) and "
                            + allUsers.size() + " user(s)");
        }

        try {
            return wb.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate Excel workbook.", ex);
        }
    }

    private void writeSummarySheet(
            XlsxWorkbookWriter wb, User admin, LocalDateTime exportedAt, Filter f,
            List<Incident> incidentList, List<User> allUsers, List<User> students,
            List<User> officers, List<User> admins, List<IncidentCategory> cats,
            List<EmergencyContact> contacts, List<CampusLocation> locs,
            List<IncidentAssignment> assignList, List<IncidentUpdate> histList,
            List<SafetyAnnouncement> annList, List<ResponderShift> shiftList,
            List<SlaPolicy> slaList, List<AuditLog> auditList) {
        var sheet = wb.addSheet("Summary").headers(List.of("Metric", "Value", "Notes"));
        sheet.row(List.of("System", "Bahir Dar Institute of Technology (BiT) - UCSIRS", "University Campus Safety & Incident Reporting System"));
        sheet.row(List.of("Exported At", fmt(exportedAt), "Server local timestamp"));
        sheet.row(List.of("Exported By", admin.getFullName() + " (" + admin.getEmail() + ")", "Authenticated Administrator"));
        sheet.row(List.of("Applied Incident Filters", describeFilter(f), "Filter criteria applied to Incident Reports sheet"));
        sheet.row(List.of("Incident Reports", incidentList.size(), "Matching incident reports included"));
        sheet.row(List.of("Open Incidents (Exported)", incidentList.stream().filter(i -> i.getStatus() != IncidentStatus.CLOSED).count(), "Non-closed incidents in export"));
        sheet.row(List.of("Closed Incidents (Exported)", incidentList.stream().filter(i -> i.getStatus() == IncidentStatus.CLOSED).count(), "Closed incidents in export"));
        sheet.row(List.of("Anonymous Reports (Exported)", incidentList.stream().filter(Incident::isAnonymous).count(), "Identity protected"));
        sheet.row(List.of("Total Registered Users", allUsers.size(), "Credentials and password hashes omitted"));
        sheet.row(List.of("Students & Reporters", students.size(), "Role USER"));
        sheet.row(List.of("Security Officers", officers.size(), "Role OFFICER"));
        sheet.row(List.of("Administrators", admins.size(), "Role ADMIN"));
        sheet.row(List.of("Incident Categories", cats.size(), "Active and inactive categories"));
        sheet.row(List.of("Departments & Emergency Contacts", contacts.size(), "Configured campus emergency contacts"));
        sheet.row(List.of("Campus Zones / Locations", locs.size(), "Configured BiT campus zones"));
        sheet.row(List.of("Assignments", assignList.size(), "Officer assignment records"));
        sheet.row(List.of("Incident History Entries", histList.size(), "Complete immutable timeline updates"));
        sheet.row(List.of("Safety Announcements", annList.size(), "Public and role-targeted advisories"));
        sheet.row(List.of("Responder Shifts", shiftList.size(), "Scheduled/active officer shifts"));
        sheet.row(List.of("SLA Policies", slaList.size(), "Configured response/resolution targets"));
        sheet.row(List.of("Audit Logs Included", auditList.size(), "Most recent security/audit entries"));
    }

    private void writeIncidentsSheet(XlsxWorkbookWriter wb, List<Incident> list) {
        var sheet = wb.addSheet("Incident Reports").headers(List.of(
                "Reference", "Public ID", "Category", "Location", "Latitude", "Longitude",
                "Incident Date", "Priority", "Status", "Reporter", "Anonymous", "Urgent",
                "Assigned Officer", "Created At", "Updated At", "Closed At", "Exported At", "Description"));
        for (Incident i : list) {
            boolean urgent = i.getPriority().name().equals("HIGH") || i.getPriority().name().equals("CRITICAL");
            String reporter = i.isAnonymous() || i.getReporter() == null ? "Anonymous" : i.getReporter().getFullName();
            String officer = i.getAssignedOfficer() == null ? "" : i.getAssignedOfficer().getFullName();
            sheet.row(List.of(
                    i.getReference(),
                    i.getPublicId().toString(),
                    i.getCategory().getName(),
                    i.getLocation(),
                    i.getLatitude() != null ? i.getLatitude() : "",
                    i.getLongitude() != null ? i.getLongitude() : "",
                    fmt(i.getIncidentDatetime()),
                    i.getPriority().getLabel(),
                    i.getStatus().getLabel(),
                    reporter,
                    i.isAnonymous() ? "Yes" : "No",
                    urgent ? "Yes" : "No",
                    officer,
                    fmt(i.getCreatedAt()),
                    fmt(i.getUpdatedAt()),
                    fmt(i.getClosedAt()),
                    fmt(i.getExportedAt()),
                    i.getDescription()));
        }
    }

    private void writeUsersSheet(XlsxWorkbookWriter wb, String sheetName, List<User> list) {
        var sheet = wb.addSheet(sheetName).headers(List.of(
                "Public ID", "Full Name", "Email", "Role", "Position / Job",
                "Account Status", "Phone", "Created At", "Updated At"));
        for (User u : list) {
            sheet.row(List.of(
                    u.getPublicId().toString(),
                    u.getFullName(),
                    u.getEmail(),
                    u.getRole().getLabel(),
                    u.getJob() != null ? u.getJob().getLabel() : "",
                    u.getAccountStatus().name(),
                    u.getPhone() != null ? u.getPhone() : "",
                    fmt(u.getCreatedAt()),
                    fmt(u.getUpdatedAt())));
        }
    }

    private void writeOfficersSheet(XlsxWorkbookWriter wb, List<User> officers, Map<Long, long[]> stats) {
        var sheet = wb.addSheet("Security Officers").headers(List.of(
                "Public ID", "Full Name", "Email", "Account Status", "Phone",
                "Active Incidents", "Resolved Incidents", "Closed Incidents", "Created At"));
        for (User o : officers) {
            long[] counts = stats.getOrDefault(o.getId(), new long[3]);
            sheet.row(List.of(
                    o.getPublicId().toString(),
                    o.getFullName(),
                    o.getEmail(),
                    o.getAccountStatus().name(),
                    o.getPhone() != null ? o.getPhone() : "",
                    counts[0],
                    counts[1],
                    counts[2],
                    fmt(o.getCreatedAt())));
        }
    }

    private void writeCategoriesSheet(XlsxWorkbookWriter wb, List<IncidentCategory> cats) {
        var sheet = wb.addSheet("Incident Categories").headers(List.of(
                "Category ID", "Name", "Description", "Active", "Incident Count", "Created At"));
        for (IncidentCategory c : cats) {
            sheet.row(List.of(
                    c.getId(),
                    c.getName(),
                    c.getDescription() != null ? c.getDescription() : "",
                    c.isActive() ? "Active" : "Inactive",
                    incidents.countByCategoryId(c.getId()),
                    fmt(c.getCreatedAt())));
        }
    }

    private void writeDepartmentsAndContactsSheet(
            XlsxWorkbookWriter wb, List<EmergencyContact> contacts, List<CampusLocation> locations) {
        var sheet = wb.addSheet("Departments & Contacts").headers(List.of(
                "Record Type", "Public ID", "Name", "Department / Zone", "Phone",
                "Alternate Phone", "Email", "Available Hours / Coordinates", "Status", "Created At"));
        for (EmergencyContact c : contacts) {
            sheet.row(List.of(
                    "Emergency Contact",
                    c.getPublicId().toString(),
                    c.getName(),
                    c.getDepartment(),
                    c.getPhone(),
                    c.getAlternatePhone() != null ? c.getAlternatePhone() : "",
                    c.getEmail() != null ? c.getEmail() : "",
                    c.getAvailableHours() != null ? c.getAvailableHours() : "",
                    c.isActive() ? "Active" : "Inactive",
                    fmt(c.getCreatedAt())));
        }
        for (CampusLocation l : locations) {
            String coords = (l.getLatitude() != null && l.getLongitude() != null)
                    ? l.getLatitude() + ", " + l.getLongitude() : "";
            sheet.row(List.of(
                    "Campus Location (" + l.getCode() + ")",
                    l.getPublicId().toString(),
                    l.getName(),
                    l.getBuildingOrZone() != null ? l.getBuildingOrZone() : "",
                    "",
                    "",
                    "",
                    coords,
                    l.isActive() ? "Active" : "Inactive",
                    fmt(l.getCreatedAt())));
        }
    }

    private void writeAssignmentsSheet(XlsxWorkbookWriter wb, List<IncidentAssignment> list) {
        var sheet = wb.addSheet("Assignments").headers(List.of(
                "Assignment ID", "Incident Reference", "Assigned Officer", "Assigned By", "Note", "Assigned At"));
        for (IncidentAssignment a : list) {
            sheet.row(List.of(
                    a.getId(),
                    a.getIncident().getReference(),
                    a.getOfficer().getFullName(),
                    a.getAssignedBy().getFullName(),
                    a.getNote() != null ? a.getNote() : "",
                    fmt(a.getAssignedAt())));
        }
    }

    private void writeHistorySheet(XlsxWorkbookWriter wb, List<IncidentUpdate> list) {
        var sheet = wb.addSheet("Incident History").headers(List.of(
                "Update ID", "Incident Reference", "Update Type", "Status", "Actor",
                "Actor Role", "Visible To Reporter", "Note", "Timestamp"));
        for (IncidentUpdate u : list) {
            String actor = u.getUpdatedBy() == null ? "Anonymous Reporter" : u.getUpdatedBy().getFullName();
            String role = u.getUpdatedBy() == null ? "" : u.getUpdatedBy().getRole().getLabel();
            sheet.row(List.of(
                    u.getId(),
                    u.getIncident().getReference(),
                    u.getUpdateType().name(),
                    u.getStatus().getLabel(),
                    actor,
                    role,
                    u.isVisibleToReporter() ? "Yes" : "No",
                    u.getUpdateNote(),
                    fmt(u.getCreatedAt())));
        }
    }

    private void writeOperationalSheet(
            XlsxWorkbookWriter wb, List<SafetyAnnouncement> annList,
            List<ResponderShift> shiftList, List<SlaPolicy> slaList, List<AuditLog> auditList) {
        var annSheet = wb.addSheet("Announcements").headers(List.of(
                "Public ID", "Title", "Severity", "Target Audience", "Location",
                "Published By", "Active", "Expires At", "Created At", "Message"));
        for (SafetyAnnouncement a : annList) {
            annSheet.row(List.of(
                    a.getPublicId().toString(),
                    a.getTitle(),
                    a.getSeverity().name(),
                    a.getTargetRole() != null ? a.getTargetRole().name() : "Public / All",
                    a.getCampusLocation() != null ? a.getCampusLocation().getName() : "All Campus",
                    a.getPublishedBy().getFullName(),
                    a.isActive() ? "Active" : "Unpublished",
                    fmt(a.getExpiresAt()),
                    fmt(a.getCreatedAt()),
                    a.getMessage()));
        }

        var opsSheet = wb.addSheet("Shifts & SLA Policies").headers(List.of(
                "Record Type", "Public ID", "Name / Officer", "Target / Zone",
                "Window / Targets", "Status", "Created At"));
        for (ResponderShift s : shiftList) {
            opsSheet.row(List.of(
                    "Responder Shift",
                    s.getPublicId().toString(),
                    s.getOfficer().getFullName(),
                    s.getCampusLocation() != null ? s.getCampusLocation().getName() : "General Campus",
                    fmt(s.getShiftStart()) + " -> " + fmt(s.getShiftEnd()),
                    s.getStatus().getLabel(),
                    fmt(s.getCreatedAt())));
        }
        for (SlaPolicy p : slaList) {
            opsSheet.row(List.of(
                    "SLA Policy",
                    p.getPublicId().toString(),
                    p.getName(),
                    p.getCategory() != null ? p.getCategory().getName() : "All Categories",
                    "Resp: " + p.getResponseTargetMinutes() + "m, Esc: " + p.getEscalationMinutes()
                            + "m, Res: " + p.getResolutionTargetMinutes() + "m",
                    p.isActive() ? "Active" : "Inactive",
                    fmt(p.getCreatedAt())));
        }

        var auditSheet = wb.addSheet("Audit Logs").headers(List.of(
                "Audit ID", "Timestamp", "Actor Email", "Actor Role",
                "Action", "Entity Type", "Entity ID", "Details"));
        for (AuditLog al : auditList) {
            auditSheet.row(List.of(
                    al.getId(),
                    fmt(al.getCreatedAt()),
                    al.getActorEmail() != null ? al.getActorEmail() : "System / Anonymous",
                    al.getActorRole() != null ? al.getActorRole() : "",
                    al.getAction(),
                    al.getEntityType(),
                    al.getEntityId() != null ? al.getEntityId() : "",
                    al.getDetails() != null ? al.getDetails() : ""));
        }
    }

    private Map<Long, long[]> computeOfficerStats() {
        Map<Long, long[]> counts = new HashMap<>();
        for (Object[] row : incidents.countByOfficerAndStatus()) {
            Long officerId = (Long) row[0];
            IncidentStatus status = (IncidentStatus) row[1];
            long n = (Long) row[2];
            long[] c = counts.computeIfAbsent(officerId, k -> new long[3]);
            switch (status) {
                case ASSIGNED, IN_PROGRESS -> c[0] += n;
                case RESOLVED -> c[1] += n;
                case CLOSED -> c[2] += n;
                default -> {
                }
            }
        }
        return counts;
    }

    private static Specification<Incident> buildIncidentSpec(Filter f) {
        Specification<Incident> spec = IncidentSpecs.scopedTo(Role.ADMIN, null);
        if (f.status() != null) {
            spec = spec.and(IncidentSpecs.hasStatus(f.status()));
        }
        if (f.priority() != null) {
            spec = spec.and(IncidentSpecs.hasPriority(f.priority()));
        }
        if (f.categoryId() != null) {
            spec = spec.and(IncidentSpecs.hasCategory(f.categoryId()));
        }
        if (f.officerId() != null) {
            spec = spec.and(IncidentSpecs.assignedTo(f.officerId()));
        }
        if (Boolean.TRUE.equals(f.unassigned())) {
            spec = spec.and(IncidentSpecs.unassigned());
        }
        Specification<Incident> keyword = IncidentSpecs.keyword(f.q(), true);
        if (keyword != null) {
            spec = spec.and(keyword);
        }
        if (f.from() != null) {
            spec = spec.and(IncidentSpecs.createdFrom(f.from()));
        }
        if (f.to() != null) {
            spec = spec.and(IncidentSpecs.createdTo(f.to()));
        }
        return spec;
    }

    private static Sort sortFor(String sort) {
        String key = sort == null ? "newest" : sort;
        return switch (key) {
            case "oldest" -> Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));
            case "updated" -> Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.DESC, "id"));
            default -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        };
    }

    private static String describeFilter(Filter f) {
        StringBuilder sb = new StringBuilder();
        if (f.status() != null) sb.append("status=").append(f.status().name()).append(' ');
        if (f.priority() != null) sb.append("priority=").append(f.priority().name()).append(' ');
        if (f.categoryId() != null) sb.append("categoryId=").append(f.categoryId()).append(' ');
        if (f.officerId() != null) sb.append("officerId=").append(f.officerId()).append(' ');
        if (Boolean.TRUE.equals(f.unassigned())) sb.append("unassigned=true ");
        if (f.from() != null) sb.append("from=").append(f.from()).append(' ');
        if (f.to() != null) sb.append("to=").append(f.to()).append(' ');
        if (f.q() != null && !f.q().isBlank()) sb.append("q=\"").append(f.q().trim()).append("\" ");
        return sb.isEmpty() ? "None (All system records)" : sb.toString().trim();
    }

    private static String fmt(LocalDateTime dt) {
        return dt == null ? "" : dt.format(TS_FMT);
    }
}
