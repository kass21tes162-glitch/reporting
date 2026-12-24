package com.bahrdar_university.incident_reporting_system.security;

import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Job;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleOAuth2UserServiceTest {

    @Mock
    private UserRepository users;

    @Mock
    private IAuditLogService auditLog;

    private GoogleOAuth2UserService service;

    @BeforeEach
    void setUp() {
        service = new GoogleOAuth2UserService(users, auditLog);
    }

    private static OidcUser oidcUser(String sub, String email, Object emailVerified, String name) {
        Map<String, Object> claims = new LinkedHashMap<>();
        if (sub != null) claims.put("sub", sub);
        if (email != null) claims.put("email", email);
        if (emailVerified != null) claims.put("email_verified", emailVerified);
        if (name != null) claims.put("name", name);
        OidcIdToken token = new OidcIdToken("token-value", Instant.now(), Instant.now().plusSeconds(300), claims);
        return new DefaultOidcUser(List.of(), token, email != null ? "email" : "sub");
    }

    private static User existingUser(Long id, String email, Role role, AccountStatus status,
                                     String passwordHash, String googleSubject) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFullName("Existing " + role.name());
        u.setRole(role);
        u.setJob(Job.STUDENT);
        u.setAccountStatus(status);
        u.setPasswordHash(passwordHash);
        u.setGoogleSubject(googleSubject);
        u.setAuthProvider(passwordHash != null ? User.AUTH_PROVIDER_LOCAL : User.AUTH_PROVIDER_GOOGLE);
        u.setSessionVersion(1L);
        return u;
    }

    @Test
    void newVerifiedGoogleUserFromAnyDomainCreatesUserRoleWithGoogleProvider() {
        when(users.findByGoogleSubject("google-sub-1")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("visitor@custom-domain.org")).thenReturn(Optional.empty());
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });

        OidcUser result = service.processOidcUser(
                oidcUser("google-sub-1", "Visitor@Custom-Domain.ORG", true, "A".repeat(120)));

        assertThat(result).isInstanceOf(GoogleOidcUserPrincipal.class);
        UserPrincipal principal = (UserPrincipal) result;
        assertThat(principal.getId()).isEqualTo(42L);
        assertThat(principal.getUsername()).isEqualTo("visitor@custom-domain.org");
        assertThat(principal.getRole()).isEqualTo(Role.USER);
        assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(users).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getPasswordHash()).isNull();
        assertThat(saved.getGoogleSubject()).isEqualTo("google-sub-1");
        assertThat(saved.getAuthProvider()).isEqualTo(User.AUTH_PROVIDER_GOOGLE);
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(saved.getJob()).isEqualTo(Job.OTHER);
        assertThat(saved.getFullName()).hasSize(100);
        verify(auditLog).record(eq(saved), eq("USER_CREATED"), eq("USER"), any(), any());
    }

    @Test
    void returningGoogleUserMatchesBySubjectAndPreservesRole() {
        User existing = existingUser(10L, "student@gmail.com", Role.USER, AccountStatus.ACTIVE, null, "sub-existing");
        when(users.findByGoogleSubject("sub-existing")).thenReturn(Optional.of(existing));

        OidcUser result = service.processOidcUser(
                oidcUser("sub-existing", "changed-email@gmail.com", true, "Student"));

        assertThat(result).isInstanceOf(GoogleOidcUserPrincipal.class);
        assertThat(((UserPrincipal) result).getId()).isEqualTo(10L);
        verify(users, never()).save(any());
        verify(auditLog).record(eq(existing), eq("GOOGLE_LOGIN_SUCCESS"), eq("USER"), any(), any());
    }

    @Test
    void rejectsUnverifiedOrMissingEmailOrMissingSubject() {
        assertThatThrownBy(() -> service.processOidcUser(
                oidcUser("sub-1", "a@gmail.com", false, "User")))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("unverified_email"));

        assertThatThrownBy(() -> service.processOidcUser(
                oidcUser("sub-1", null, true, "User")))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("missing_email"));

        assertThatThrownBy(() -> service.processOidcUser(
                oidcUser(null, "a@gmail.com", true, "User")))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("missing_subject"));
    }

    @Test
    void rejectsInactiveGoogleUser() {
        User inactive = existingUser(11L, "old@gmail.com", Role.USER, AccountStatus.INACTIVE, null, "sub-inactive");
        when(users.findByGoogleSubject("sub-inactive")).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> service.processOidcUser(
                oidcUser("sub-inactive", "old@gmail.com", true, "Old")))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("account_inactive"));
    }

    @Test
    void existingLocalUserWithVerifiedGoogleEmailLinksAndPreservesRoleAndPassword() {
        User localUser = existingUser(12L, "abebe@gmail.com", Role.USER, AccountStatus.ACTIVE, "bcryptHash", null);
        when(users.findByGoogleSubject("sub-new-google")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("abebe@gmail.com")).thenReturn(Optional.of(localUser));
        when(users.save(localUser)).thenReturn(localUser);

        OidcUser result = service.processOidcUser(
                oidcUser("sub-new-google", "Abebe@Gmail.com", true, "Abebe"));

        assertThat(result).isInstanceOf(GoogleOidcUserPrincipal.class);
        UserPrincipal principal = (UserPrincipal) result;
        assertThat(principal.getId()).isEqualTo(12L);
        assertThat(principal.getRole()).isEqualTo(Role.USER);
        assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
        assertThat(localUser.getGoogleSubject()).isEqualTo("sub-new-google");
        assertThat(localUser.getPasswordHash()).isEqualTo("bcryptHash");
        assertThat(localUser.getRole()).isEqualTo(Role.USER);
        verify(users).save(localUser);
        verify(auditLog).record(eq(localUser), eq("GOOGLE_ACCOUNT_LINKED"), eq("USER"), any(), any());
    }

    @Test
    void existingOfficerAndAdminWithVerifiedGoogleEmailLinkAndPreserveRoles() {
        User officer = existingUser(2L, "officer@bdu.edu.et", Role.OFFICER, AccountStatus.ACTIVE, "bcryptOfficer", null);
        when(users.findByGoogleSubject("sub-officer")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("officer@bdu.edu.et")).thenReturn(Optional.of(officer));
        when(users.save(officer)).thenReturn(officer);

        OidcUser officerResult = service.processOidcUser(
                oidcUser("sub-officer", "officer@bdu.edu.et", true, "Officer"));
        assertThat(officerResult).isInstanceOf(GoogleOidcUserPrincipal.class);
        assertThat(((UserPrincipal) officerResult).getId()).isEqualTo(2L);
        assertThat(((UserPrincipal) officerResult).getRole()).isEqualTo(Role.OFFICER);
        assertThat(officerResult.getAuthorities()).extracting("authority").containsExactly("ROLE_OFFICER");
        assertThat(officer.getGoogleSubject()).isEqualTo("sub-officer");
        assertThat(officer.getPasswordHash()).isEqualTo("bcryptOfficer");
        assertThat(officer.getRole()).isEqualTo(Role.OFFICER);
        verify(users).save(officer);
        verify(auditLog).record(eq(officer), eq("GOOGLE_ACCOUNT_LINKED"), eq("USER"), any(), any());

        User admin = existingUser(1L, "admin@bdu.edu.et", Role.ADMIN, AccountStatus.ACTIVE, "bcryptAdmin", null);
        when(users.findByGoogleSubject("sub-admin")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("admin@bdu.edu.et")).thenReturn(Optional.of(admin));
        when(users.save(admin)).thenReturn(admin);

        OidcUser adminResult = service.processOidcUser(
                oidcUser("sub-admin", "ADMIN@bdu.edu.et", true, "Admin"));
        assertThat(adminResult).isInstanceOf(GoogleOidcUserPrincipal.class);
        assertThat(((UserPrincipal) adminResult).getId()).isEqualTo(1L);
        assertThat(((UserPrincipal) adminResult).getRole()).isEqualTo(Role.ADMIN);
        assertThat(adminResult.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");
        assertThat(admin.getGoogleSubject()).isEqualTo("sub-admin");
        assertThat(admin.getPasswordHash()).isEqualTo("bcryptAdmin");
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        verify(users).save(admin);
        verify(auditLog).record(eq(admin), eq("GOOGLE_ACCOUNT_LINKED"), eq("USER"), any(), any());
    }

    @Test
    void rejectsInactiveExistingAccountMatchedByEmail() {
        User inactiveAdmin = existingUser(3L, "disabled.admin@bdu.edu.et", Role.ADMIN, AccountStatus.INACTIVE, "hash", null);
        when(users.findByGoogleSubject("sub-disabled")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("disabled.admin@bdu.edu.et")).thenReturn(Optional.of(inactiveAdmin));

        assertThatThrownBy(() -> service.processOidcUser(
                oidcUser("sub-disabled", "disabled.admin@bdu.edu.et", true, "Disabled Admin")))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("account_inactive"));

        verify(users, never()).save(any());
    }

    @Test
    void rejectsDifferentGoogleSubjectForAlreadyLinkedUser() {
        User linked = existingUser(15L, "linked@gmail.com", Role.USER, AccountStatus.ACTIVE, "hash", "sub-original");
        when(users.findByGoogleSubject("sub-different")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("linked@gmail.com")).thenReturn(Optional.of(linked));

        assertThatThrownBy(() -> service.processOidcUser(
                oidcUser("sub-different", "linked@gmail.com", true, "Linked")))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("google_account_conflict"));
    }

    @Test
    void completePendingLinkSucceedsOnlyForMatchingActiveUserAndNonExpiredToken() {
        User localUser = existingUser(20L, "abebe@gmail.com", Role.USER, AccountStatus.ACTIVE, "bcryptHash", null);
        when(users.findById(20L)).thenReturn(Optional.of(localUser));
        when(users.findByGoogleSubject("sub-20")).thenReturn(Optional.empty());
        when(users.save(localUser)).thenReturn(localUser);

        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(GoogleOAuth2UserService.PENDING_LINK_SESSION_ATTR,
                new GoogleOAuth2UserService.PendingGoogleLink("sub-20", "abebe@gmail.com", Instant.now()));
        req.setSession(session);

        boolean linked = service.completePendingLink(req, new UserPrincipal(localUser));

        assertThat(linked).isTrue();
        assertThat(localUser.getGoogleSubject()).isEqualTo("sub-20");
        assertThat(localUser.getPasswordHash()).isEqualTo("bcryptHash");
        assertThat(session.getAttribute(GoogleOAuth2UserService.PENDING_LINK_SESSION_ATTR)).isNull();
        verify(auditLog).record(eq(localUser), eq("GOOGLE_ACCOUNT_LINKED"), eq("USER"), any(), any());
    }

    @Test
    void completePendingLinkRejectsMismatchedEmailOrExpiredOrStaff() {
        User otherUser = existingUser(21L, "other@gmail.com", Role.USER, AccountStatus.ACTIVE, "hash", null);
        MockHttpServletRequest req1 = new MockHttpServletRequest();
        MockHttpSession s1 = new MockHttpSession();
        s1.setAttribute(GoogleOAuth2UserService.PENDING_LINK_SESSION_ATTR,
                new GoogleOAuth2UserService.PendingGoogleLink("sub-victim", "victim@gmail.com", Instant.now()));
        req1.setSession(s1);
        assertThat(service.completePendingLink(req1, new UserPrincipal(otherUser))).isFalse();
        assertThat(s1.getAttribute(GoogleOAuth2UserService.PENDING_LINK_SESSION_ATTR)).isNull();

        User victim = existingUser(22L, "victim@gmail.com", Role.USER, AccountStatus.ACTIVE, "hash", null);
        MockHttpServletRequest req2 = new MockHttpServletRequest();
        MockHttpSession s2 = new MockHttpSession();
        s2.setAttribute(GoogleOAuth2UserService.PENDING_LINK_SESSION_ATTR,
                new GoogleOAuth2UserService.PendingGoogleLink("sub-victim", "victim@gmail.com",
                        Instant.now().minus(GoogleOAuth2UserService.PENDING_LINK_TTL).minusSeconds(1)));
        req2.setSession(s2);
        assertThat(service.completePendingLink(req2, new UserPrincipal(victim))).isFalse();

        User officer = existingUser(23L, "officer@bdu.edu.et", Role.OFFICER, AccountStatus.ACTIVE, "hash", null);
        MockHttpServletRequest req3 = new MockHttpServletRequest();
        MockHttpSession s3 = new MockHttpSession();
        s3.setAttribute(GoogleOAuth2UserService.PENDING_LINK_SESSION_ATTR,
                new GoogleOAuth2UserService.PendingGoogleLink("sub-officer", "officer@bdu.edu.et", Instant.now()));
        req3.setSession(s3);
        assertThat(service.completePendingLink(req3, new UserPrincipal(officer))).isFalse();

        verify(users, never()).save(any());
    }
}
