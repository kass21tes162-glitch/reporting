package com.bahrdar_university.incident_reporting_system.security;

import com.bahrdar_university.incident_reporting_system.business.controller.AdminExcelExportController;
import com.bahrdar_university.incident_reporting_system.business.controller.EmergencyContactController;
import com.bahrdar_university.incident_reporting_system.business.controller.IncidentController;
import com.bahrdar_university.incident_reporting_system.business.controller.ResponderOpsController;
import com.bahrdar_university.incident_reporting_system.business.dto.EmergencyContactDtos.EmergencyContactDto;
import com.bahrdar_university.incident_reporting_system.business.dto.IncidentDtos.*;
import com.bahrdar_university.incident_reporting_system.business.dto.ResponderOpsDtos.AnnouncementDto;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.exception.GlobalExceptionHandler;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        AdminExcelExportController.class,
        EmergencyContactController.class,
        ResponderOpsController.class,
        IncidentController.class
})
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class PublicAndAdminEndpointsSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private UserDetailsService userDetailsService;
    @MockitoBean private IAdminExcelExportService excelExportService;
    @MockitoBean private IEmergencyContactService emergencyContactService;
    @MockitoBean private IResponderDeviceService deviceService;
    @MockitoBean private IResponderShiftService shiftService;
    @MockitoBean private ISafetyAnnouncementService announcementService;
    @MockitoBean private ISlaPolicyService slaPolicyService;
    @MockitoBean private IIncidentService incidentService;

    private static User buildUser(Long id, Role role) {
        User u = new User();
        u.setId(id);
        u.setEmail(role.name().toLowerCase() + "@bdu.edu.et");
        u.setFullName(role.name());
        u.setPasswordHash("hashed");
        u.setRole(role);
        u.setAccountStatus(AccountStatus.ACTIVE);
        u.setSessionVersion(0L);
        return u;
    }

    @Test
    void publicAnnouncementsAndEmergencyContactsAreAccessibleWithoutLogin() throws Exception {
        when(announcementService.visibleFor(null)).thenReturn(List.of(
                new AnnouncementDto(UUID.randomUUID(), "Campus Power Notice", "Maintenance 18:00.",
                        "URGENT", null, null, "Admin", true, null, LocalDateTime.now())));
        when(emergencyContactService.list(false)).thenReturn(List.of(
                new EmergencyContactDto(UUID.randomUUID(), "Campus Security Desk", "Security",
                        "+251582200001", null, null, "24/7", 1, true)));

        mockMvc.perform(get("/api/announcements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Campus Power Notice"))
                .andExpect(jsonPath("$[0].severity").value("URGENT"));

        mockMvc.perform(get("/api/emergency-contacts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Campus Security Desk"));
    }

    @Test
    void excelExportAndReopenAreRestrictedToAdmins() throws Exception {
        User officer = buildUser(2L, Role.OFFICER);
        User admin = buildUser(1L, Role.ADMIN);
        when(userRepository.findById(2L)).thenReturn(Optional.of(officer));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        mockMvc.perform(get("/api/admin/export/excel"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/export/excel").with(user(new UserPrincipal(officer))))
                .andExpect(status().isForbidden());

        when(excelExportService.exportSystemWorkbook(any(), any())).thenReturn(new byte[]{80, 75, 3, 4});
        mockMvc.perform(get("/api/admin/export/excel").with(user(new UserPrincipal(admin))))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(".xlsx")))
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));

        UUID incId = UUID.randomUUID();
        mockMvc.perform(post("/api/incidents/" + incId + "/reopen")
                        .with(user(new UserPrincipal(officer)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Reopen attempt\"}"))
                .andExpect(status().isForbidden());

        when(incidentService.reopen(any(), any(), any())).thenReturn(new Detail(
                incId, "INC-000010", new CategoryRef(1L, "Security"), "Main Gate", null, null,
                LocalDateTime.now(), "Desc", "HIGH", "High", false, false, "UNDER_REVIEW", "Under Review",
                LocalDateTime.now(), LocalDateTime.now(), null, null, null, null, false,
                List.of(), List.of(), List.of(), new Actions(List.of(), true, true, true, true, false)));

        mockMvc.perform(post("/api/incidents/" + incId + "/reopen")
                        .with(user(new UserPrincipal(admin)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"New witness statement\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"));
    }
}
