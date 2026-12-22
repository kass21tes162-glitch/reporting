# Section G: Security Documentation

## 1. Authentication & Session Lifecycle
- **Password Storage:** `BCryptPasswordEncoder` (adaptive salted hash in `users.password_hash`). Plaintext passwords are never stored, returned in DTOs, or written to logs/exports.
- **Session Management:** Server-side `HttpSession` with `JSESSIONID` cookie (`httpOnly: true`, `same-site: lax`, `max-age` governed by Tomcat session configuration) plus frontend 15-minute inactivity auto-logout timer in `shell.js`.
- **Session Revocation (`session_version`):** Changing or resetting a password or deactivating an account triggers `ActiveAccountFilter` on the next HTTP request, returning HTTP `401` and destroying invalid sessions immediately.
- **Brute-Force Protection (`LoginRateLimiter`):** Tracks failed logins by `(email + client IP)` window; **5 failed attempts** trigger HTTP `429 Too Many Requests` (`{"status": 429, ...}`) even if the correct password is supplied before the lockout window expires.

---

## 2. Authorization & Anti-Enumeration
- **Method-Level RBAC:** `@EnableMethodSecurity` with `@PreAuthorize("hasRole('ADMIN')")`, `hasAnyRole('OFFICER','ADMIN')`, etc., rejecting unauthorized roles with HTTP `403`.
- **Object-Level Access (`AccessPolicy`):**
  - `USER`: Can only read their own non-anonymous incidents (`!incident.isAnonymous() && reporter.id == viewer.id`). Attempting to query another user's incident or an anonymous incident returns HTTP **`404 Not Found`** so report existence is not leaked.
  - `OFFICER`: Can only view/act on incidents currently assigned to them.
  - `ADMIN`: Full administrative access across incidents, reopen workflows, user management, and Excel exports, with self-deactivation protection (`UserService`).
- **Reopen Guard:** Only `ADMIN` can transition `CLOSED -> UNDER_REVIEW` (enforced both on `/api/incidents/{id}/reopen` via `@PreAuthorize("hasRole('ADMIN')")` and inside `IncidentService.changeStatus` via `AccessPolicy.requireAdmin`).

---

## 3. CSRF & HTTP Security Headers
- **CSRF:** Enabled globally via `CookieCsrfTokenRepository.withHttpOnlyFalse()` and `CsrfTokenRequestAttributeHandler` with `setCsrfRequestAttributeName(null)` (raw SPA mode in `SecurityConfig`). All mutating requests require `X-XSRF-TOKEN`.
- **Headers configured in `SecurityConfig`:**
  - `Content-Security-Policy`: Restricts scripts/styles to `'self'`, images to `'self' data: blob:`, forbids unsafe inline JS execution on app portals.
  - `X-Content-Type-Options: nosniff` (including uploaded image streaming endpoints).
  - `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`.
  - Cache-Control `no-store` on sensitive JSON/image/export downloads.

---

## 4. Input Validation & Upload Safety
- **Phone Validation (`@ValidPhone` + `PhoneValidator` + `ui.js`):** Rejects formatted strings containing fewer than 7 digits or **more than 12 digits** (normalized digit count), blocking invalid entries at both the HTML form level and Jakarta Bean Validation / service layers.
- **Image Upload Verification (`ImageStorageService`):**
  - Enforces maximum 3 images per incident, max 5 MB per file (`spring.servlet.multipart.max-file-size: 5MB`).
  - Reads binary magic bytes directly from the uploaded stream (`FF D8 FF` for JPEG, `89 50 4E 47 0D 0A 1A 0A` for PNG) rather than trusting client `Content-Type` headers.
  - Saves files under random UUID names inside `app.storage.upload-dir`, preventing path traversal (`../`).
- **CSV / Excel Formula Injection Protection:** Both `CsvUtil` and `XlsxWorkbookWriter` prepend an apostrophe (`'`) before cell values starting with `=`, `+`, `-`, `@`, `\t`, or `\r` so exported spreadsheets cannot execute formulas in Microsoft Excel or LibreOffice.

---

## 5. Anonymous Reporting Privacy
- Unauthenticated submissions to `POST /api/incidents/anonymous` persist `reporter_id = NULL` and `is_anonymous = TRUE`.
- Authenticated `USER` submissions with `anonymous = true` also persist `is_anonymous = TRUE` and redact `reporter` in `IncidentMapper`.
- Neither the UI, REST responses, CSV exports, nor the 13-sheet `.xlsx` export reveal reporter names, emails, or phone numbers for anonymous reports (`"Anonymous"` placeholder is emitted instead).

---

## 6. Secret & Credential Hygiene
- **Excel Export Security:** `AdminExcelExportService` exports only non-secret user columns (`Public ID`, `Full Name`, `Email`, `Phone`, `Role`, `Job Position`, `Account Status`, timestamps). `passwordHash`, `sessionVersion`, `password_reset_tokens.tokenHash`, `responder_devices.deviceToken`, SMTP passwords, Brevo API keys, and AfroMessage/Twilio tokens are **strictly excluded**.
- **Notification Channel Diagnostics:** `NotificationController.channels()` masks provider credentials and never returns raw API keys or passwords to the browser or logs.
- **Audit Logging (`AuditLogService`):** All security-critical actions (`LOGIN`, `REGISTER`, `PASSWORD_RESET`, `GOOGLE_LOGIN_SUCCESS`, `GOOGLE_ACCOUNT_LINKED`, `INCIDENT_CREATED`, `INCIDENT_STATUS_CHANGED`, `INCIDENT_REOPENED`, `SYSTEM_EXCEL_EXPORTED`, `USER_UPDATED`, `EMERGENCY_CONTACT_*`, `ANNOUNCEMENT_*`) append immutable rows to `audit_logs` capturing timestamp, actor email/role, entity reference, details, and client IP.

---

## 7. Google OAuth2 (OIDC) Security
- **Conditional Registration:** Enabled in `SecurityConfig` only when both `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` are non-blank. When missing, the application logs a warning, stays secure, and redirects `GET /oauth2/authorization/google` gracefully to `/login.html?googleError=not_configured`.
- **Immutable Identity Matching (`GoogleOAuth2UserService`):** Returning Google users are matched strictly by immutable Google `sub` claim (`users.google_subject`), never by email alone. Unverified emails (`email_verified != true`), missing `sub`, missing `email`, and inactive accounts are rejected with safe error codes.
- **No Auto-Linking & Ownership Proof:** If a Google login matches an existing local `USER` email, auto-linking is blocked. A 5-minute `PendingGoogleLink` token is stored in the HTTP session (`UCSIRS_PENDING_GOOGLE_LINK`), and the user is redirected to `/login.html?googleLink=required` to verify ownership with their local password. Once verified, `completePendingLink` attaches `google_subject` while preserving the existing password hash (dual-auth).
- **Staff & Privilege Protection:** Existing `OFFICER` and `ADMIN` accounts are never auto-linked with Google (`staff_link_not_allowed`). Already-linked accounts reject a different Google `sub` (`google_account_conflict`). Brand-new verified Google users are always created strictly with `Role.USER`, `auth_provider = 'GOOGLE'`, and `password_hash = NULL`.
- **Passwordless Account Safety:** `UserDetailsServiceImpl` rejects local password login for Google-only accounts with a generic `"Invalid email or password."` error, and `UserService.changePassword` refuses local password changes when `hasLocalPassword()` is false.
- **No JWT Session Tokens:** Application authentication remains strictly stateful HTTP Session (`JSESSIONID`) + CSRF cookie (`XSRF-TOKEN`); Google's OIDC ID token is used solely during the OAuth2 callback handshake, adapted into `GoogleOidcUserPrincipal` (extending `UserPrincipal`), so `ActiveAccountFilter`, `session_version`, and all `@PreAuthorize` rules apply identically.
