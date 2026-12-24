package com.bahrdar_university.incident_reporting_system.security;

import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.enums.AccountStatus;
import com.bahrdar_university.incident_reporting_system.business.enums.Job;
import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * Handles Google OIDC sign-in with verified-email account matching and role preservation:
 * <ul>
 *   <li>Accepts any verified Google account regardless of email domain.</li>
 *   <li>Matches returning users strictly by immutable Google subject ({@code sub}).</li>
 *   <li>Matches existing active {@code USER}, {@code OFFICER}, and {@code ADMIN} accounts
 *       by exact normalized verified Google email, links {@code google_subject} once,
 *       and preserves the existing role and password hash (no duplicates).</li>
 *   <li>Never bypasses inactive account checks or conflicting Google identity checks.</li>
 *   <li>New Google accounts are always created strictly with role {@code USER}.</li>
 * </ul>
 */
public class GoogleOAuth2UserService extends OidcUserService {

    public static final String PENDING_LINK_SESSION_ATTR = "UCSIRS_PENDING_GOOGLE_LINK";
    static final Duration PENDING_LINK_TTL = Duration.ofMinutes(5);

    public record PendingGoogleLink(String subject, String email, Instant createdAt) implements Serializable {
        public boolean isExpired(Instant now) {
            return createdAt == null || now.isAfter(createdAt.plus(PENDING_LINK_TTL));
        }
    }

    public static class PendingGoogleLinkException extends OAuth2AuthenticationException {
        private final PendingGoogleLink pendingLink;

        public PendingGoogleLinkException(PendingGoogleLink pendingLink) {
            super(new OAuth2Error("google_link_required",
                    "Sign in with your password to verify ownership and link Google.", null));
            this.pendingLink = pendingLink;
        }

        public PendingGoogleLink getPendingLink() {
            return pendingLink;
        }
    }

    private final UserRepository users;
    private final IAuditLogService auditLog;

    public GoogleOAuth2UserService(UserRepository users, IAuditLogService auditLog) {
        this.users = users;
        this.auditLog = auditLog;
    }

    @Override
    @Transactional
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = superLoadUser(userRequest);
        return processOidcUser(oidcUser);
    }

    protected OidcUser superLoadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        return super.loadUser(userRequest);
    }

    @Transactional
    public OidcUser processOidcUser(OidcUser oidcUser) throws OAuth2AuthenticationException {
        String subject = clean(oidcUser.getSubject());
        if (subject == null) {
            throw oauthError("missing_subject", "Google account identifier is missing.");
        }
        String rawEmail = clean(oidcUser.getEmail());
        if (rawEmail == null) {
            throw oauthError("missing_email", "Google account email is missing.");
        }
        if (!isEmailVerified(oidcUser)) {
            throw oauthError("unverified_email", "Google email address is not verified.");
        }
        String email = rawEmail.toLowerCase(Locale.ROOT);

        // 1. Returning Google user matched by stable immutable Google subject (sub)
        Optional<User> bySubject = users.findByGoogleSubject(subject);
        if (bySubject.isPresent()) {
            User existing = bySubject.get();
            if (!existing.isActive()) {
                throw oauthError("account_inactive", "Account is inactive.");
            }
            recordAudit(existing, "GOOGLE_LOGIN_SUCCESS", existing, "Signed in with Google");
            return new GoogleOidcUserPrincipal(existing, oidcUser);
        }

        // 2. Existing account with matching verified email -> reuse & link (preserve role and password)
        Optional<User> byEmail = users.findByEmailIgnoreCase(email);
        if (byEmail.isPresent()) {
            User existing = byEmail.get();
            if (!existing.isActive()) {
                throw oauthError("account_inactive", "Account is inactive.");
            }
            if (existing.isGoogleLinked() && !subject.equals(existing.getGoogleSubject())) {
                throw oauthError("google_account_conflict",
                        "This account is already linked to a different Google identity.");
            }
            if (!existing.isGoogleLinked()) {
                existing.setGoogleSubject(subject);
                User saved = users.save(existing);
                recordAudit(saved, "GOOGLE_ACCOUNT_LINKED", saved,
                        "Linked Google identity to existing " + saved.getRole().name() + " account " + saved.getEmail());
                return new GoogleOidcUserPrincipal(saved, oidcUser);
            }
            recordAudit(existing, "GOOGLE_LOGIN_SUCCESS", existing, "Signed in with Google");
            return new GoogleOidcUserPrincipal(existing, oidcUser);
        }

        // 3. Brand-new verified Google user -> create strictly as Role.USER
        User created = new User();
        created.setFullName(deriveFullName(oidcUser.getFullName(), email));
        created.setEmail(email);
        created.setPasswordHash(null);
        created.setGoogleSubject(subject);
        created.setAuthProvider(User.AUTH_PROVIDER_GOOGLE);
        created.setRole(Role.USER);
        created.setJob(Job.OTHER);
        created.setAccountStatus(AccountStatus.ACTIVE);
        User saved = users.save(created);
        recordAudit(saved, "USER_CREATED", saved,
                "Created Google account " + saved.getEmail() + " role=" + saved.getRole().name());
        return new GoogleOidcUserPrincipal(saved, oidcUser);
    }

    /**
     * Completes a pending Google account link immediately after the user proves ownership
     * of their existing local {@code USER} account via password login.
     */
    @Transactional
    public boolean completePendingLink(HttpServletRequest request, UserPrincipal principal) {
        if (request == null || principal == null) {
            return false;
        }
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        Object attr = session.getAttribute(PENDING_LINK_SESSION_ATTR);
        session.removeAttribute(PENDING_LINK_SESSION_ATTR);
        if (!(attr instanceof PendingGoogleLink pending)) {
            return false;
        }
        if (pending.isExpired(Instant.now())) {
            return false;
        }
        if (principal.getRole() != Role.USER) {
            return false;
        }
        if (principal.getUsername() == null || !pending.email().equalsIgnoreCase(principal.getUsername().trim())) {
            return false;
        }
        Optional<User> userOpt = users.findById(principal.getId());
        if (userOpt.isEmpty()) {
            return false;
        }
        User user = userOpt.get();
        if (!user.isActive() || user.getRole() != Role.USER) {
            return false;
        }
        if (user.isGoogleLinked()) {
            return pending.subject().equals(user.getGoogleSubject());
        }
        Optional<User> alreadyLinked = users.findByGoogleSubject(pending.subject());
        if (alreadyLinked.isPresent() && !alreadyLinked.get().getId().equals(user.getId())) {
            return false;
        }
        user.setGoogleSubject(pending.subject());
        User saved = users.save(user);
        recordAudit(saved, "GOOGLE_ACCOUNT_LINKED", saved,
                "Linked Google identity to existing USER account " + saved.getEmail());
        return true;
    }

    private static boolean isEmailVerified(OidcUser oidcUser) {
        Object claim = oidcUser.getClaims().get("email_verified");
        if (claim == null) {
            claim = oidcUser.getEmailVerified();
        }
        if (claim instanceof Boolean b) {
            return b;
        }
        return claim instanceof String s && "true".equalsIgnoreCase(s.trim());
    }

    private static String deriveFullName(String nameClaim, String normalizedEmail) {
        String cleaned = clean(nameClaim);
        if (cleaned == null || cleaned.length() < 2) {
            String local = normalizedEmail.split("@")[0].replace('.', ' ').replace('_', ' ').trim();
            cleaned = local.length() >= 2 ? local : "BiT User";
        }
        return cleaned.length() > 100 ? cleaned.substring(0, 100).trim() : cleaned;
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static OAuth2AuthenticationException oauthError(String code, String message) {
        return new OAuth2AuthenticationException(new OAuth2Error(code, message, null));
    }

    private void recordAudit(User actor, String action, User target, String details) {
        if (auditLog != null) {
            auditLog.record(actor, action, "USER", target.getPublicId().toString(), details);
        }
    }
}
