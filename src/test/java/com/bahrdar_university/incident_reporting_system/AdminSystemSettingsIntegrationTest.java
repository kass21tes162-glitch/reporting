package com.bahrdar_university.incident_reporting_system;

import com.bahrdar_university.incident_reporting_system.business.entity.Incident;
import com.bahrdar_university.incident_reporting_system.business.entity.IncidentCategory;
import com.bahrdar_university.incident_reporting_system.business.entity.SlaNotificationHistory;
import com.bahrdar_university.incident_reporting_system.business.entity.SlaPolicy;
import com.bahrdar_university.incident_reporting_system.business.entity.SystemSetting;
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.IncidentStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Job;
import com.bahrdar_university.incident_reporting_system.business.enums.Priority;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.enums.SystemSettingKey;
import com.bahrdar_university.incident_reporting_system.business.repository.CategoryRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.IncidentRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.SlaNotificationHistoryRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.SlaPolicyRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.SystemSettingRepository;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISlaPolicyService;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.ISystemSettingsService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminSystemSettingsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private SystemSettingRepository systemSettingRepository;
    @Autowired private ISystemSettingsService systemSettingsService;
    @Autowired private ISlaPolicyService slaPolicyService;
    @Autowired private SlaNotificationHistoryRepository slaHistoryRepository;
    @Autowired private SlaPolicyRepository slaPolicyRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @PersistenceContext private EntityManager em;

    @Test
    void adminCanReadAndUpdateSettingsAndPersistenceSurvivesCacheClear() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User admin = saveUser("Settings Admin", "settings.admin." + suffix + "@bdu.edu.et", Role.ADMIN, "AdminPass1");
        MockHttpSession adminSession = login(admin.getEmail(), "AdminPass1");

        // Flyway initializes the 3 default settings safely with true
        mockMvc.perform(get("/api/admin/system-settings/notifications").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaMonitorEnabled").value(true))
                .andExpect(jsonPath("$.slaSmsEnabled").value(true))
                .andExpect(jsonPath("$.slaEmailEnabled").value(true))
                .andExpect(jsonPath("$.settings.length()").value(3));

        // Validation rejects missing fields
        mockMvc.perform(put("/api/admin/system-settings/notifications")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"slaMonitorEnabled":false}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.slaSmsEnabled").exists())
                .andExpect(jsonPath("$.errors.slaEmailEnabled").exists());

        // Admin updates toggles
        mockMvc.perform(put("/api/admin/system-settings/notifications")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"slaMonitorEnabled":false,"slaSmsEnabled":false,"slaEmailEnabled":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaMonitorEnabled").value(false))
                .andExpect(jsonPath("$.slaSmsEnabled").value(false))
                .andExpect(jsonPath("$.slaEmailEnabled").value(true))
                .andExpect(jsonPath("$.lastUpdatedByName").value("Settings Admin"))
                .andExpect(jsonPath("$.lastUpdatedByEmail").value(admin.getEmail()))
                .andExpect(jsonPath("$.lastUpdatedAt").isNotEmpty());

        // Simulate restart: flush + clear persistence context, then re-read directly from PostgreSQL
        em.flush();
        em.clear();

        SystemSetting monitor = systemSettingRepository.findById(SystemSettingKey.SLA_MONITOR_ENABLED.getKey()).orElseThrow();
        SystemSetting sms = systemSettingRepository.findById(SystemSettingKey.SLA_SMS_ENABLED.getKey()).orElseThrow();
        SystemSetting email = systemSettingRepository.findById(SystemSettingKey.SLA_EMAIL_ENABLED.getKey()).orElseThrow();
        assertThat(monitor.asBoolean(true)).isFalse();
        assertThat(sms.asBoolean(true)).isFalse();
        assertThat(email.asBoolean(false)).isTrue();
        assertThat(monitor.getUpdatedByName()).isEqualTo("Settings Admin");
        assertThat(systemSettingsService.isSlaMonitorEnabled()).isFalse();
        assertThat(systemSettingsService.isSlaSmsEnabled()).isFalse();
        assertThat(systemSettingsService.isSlaEmailEnabled()).isTrue();

        // When SLA monitoring is disabled in DB, SLA breach check skips execution completely
        assertThat(slaPolicyService.checkAndNotifyBreaches()).isZero();

        // Audit log recorded the settings change
        mockMvc.perform(get("/api/admin/audit-logs")
                        .session(adminSession)
                        .param("entityType", "SYSTEM_SETTINGS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("SYSTEM_SETTINGS_UPDATED"));
    }

    @Test
    void nonAdminAndAnonymousUsersCannotAccessOrModifySettings() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User officer = saveUser("Ops Officer", "settings.officer." + suffix + "@bdu.edu.et", Role.OFFICER, "Officer1");
        User student = saveUser("Ops Student", "settings.student." + suffix + "@bdu.edu.et", Role.USER, "Student1");

        MockHttpSession officerSession = login(officer.getEmail(), "Officer1");
        MockHttpSession studentSession = login(student.getEmail(), "Student1");

        String body = """
                {"slaMonitorEnabled":false,"slaSmsEnabled":false,"slaEmailEnabled":false}
                """;

        mockMvc.perform(get("/api/admin/system-settings/notifications"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/system-settings/notifications")
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/system-settings/notifications").session(officerSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/system-settings/notifications")
                        .session(officerSession).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/system-settings/notifications").session(studentSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/system-settings/notifications")
                        .session(studentSession).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void slaNotificationHistoryEnforcesUniqueConstraintAtDatabaseLevel() {
        IncidentCategory category = categoryRepository.findAll().getFirst();
        Incident inc = new Incident();
        inc.setCategory(category);
        inc.setLocation("Main Gate");
        inc.setIncidentDatetime(LocalDateTime.now().minusDays(2));
        inc.setDescription("Barrier malfunction");
        inc.setPriority(Priority.HIGH);
        inc.setStatus(IncidentStatus.SUBMITTED);
        inc = incidentRepository.saveAndFlush(inc);

        SlaPolicy policy = slaPolicyRepository.findAll().getFirst();
        LocalDateTime now = LocalDateTime.now();

        int firstClaim = slaHistoryRepository.tryClaim(
                inc.getId(), policy.getId(),
                SlaNotificationHistory.LEVEL_RESOLUTION_BREACHED,
                SlaNotificationHistory.CHANNEL_SMS,
                "+251911000099", "Admin", "Pending", now);
        int secondClaim = slaHistoryRepository.tryClaim(
                inc.getId(), policy.getId(),
                SlaNotificationHistory.LEVEL_RESOLUTION_BREACHED,
                SlaNotificationHistory.CHANNEL_SMS,
                "+251911000099", "Admin", "Pending", now);

        assertThat(firstClaim).isEqualTo(1);
        assertThat(secondClaim).isZero();

        SlaNotificationHistory duplicate = new SlaNotificationHistory();
        duplicate.setIncident(inc);
        duplicate.setSlaPolicy(policy);
        duplicate.setEscalationLevel(SlaNotificationHistory.LEVEL_RESOLUTION_BREACHED);
        duplicate.setChannel(SlaNotificationHistory.CHANNEL_SMS);
        duplicate.setRecipient("+251911000099");
        duplicate.setStatus(SlaNotificationHistory.STATUS_SENT);
        duplicate.setSentAt(now);

        assertThatThrownBy(() -> slaHistoryRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private User saveUser(String name, String email, Role role, String rawPassword) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setJob(role == Role.USER ? Job.STUDENT : Job.OTHER);
        u.setAccountStatus(AccountStatus.ACTIVE);
        return userRepository.saveAndFlush(u);
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", email)
                        .param("password", password))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }
}
