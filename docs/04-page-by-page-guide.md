# Section D: Complete Page-by-Page Documentation

This document covers **every implemented HTML page and operational module** in `src/main/resources/static/`. Pages mentioned in high-level specs that do **not** exist as separate pages are explicitly identified in Section 5 ("Implementation Coverage Notes").

---

## 1. Public Pages

### 1.1 Home Page (`/index.html` / `/`)
1. **Page name:** Public Home Page (`index.html` + `js/pages/index.js`)
2. **Purpose:** Public campus safety portal showcasing BiT safety overview, public announcements, clickable emergency contacts, gallery, and entry points for anonymous reporting or sign-in.
3. **Target user/role:** Anonymous Visitors (and authenticated users; nav dynamically adapts if `/api/auth/me` succeeds).
4. **Main interface components:** Sticky `#000000` header bar, full-bleed 7-slide campus hero slideshow, Features grid, Campus Safety Announcements grid (`#public-announcements`), Emergency Contacts grid (`#public-contacts`), 4-step workflow overview, Who Can Report cards, Campus Zone badge card, Campus Gallery grid, and solid `#000000` footer with emergency phone/email.
5. **Available buttons and actions:** `Anonymous Report` (`/user/submit-incident.html`), `Sign in` (`/login.html`), hero slide dot controls, announcement `View details` modal button, clickable `tel:` call buttons on each emergency contact, and (if logged in) `Open Dashboard`.
6. **Form fields & validation:** None (display/navigation page).
7. **Frontend functionality:** Fetches `GET /api/announcements` (sorts `URGENT` -> `WARNING` -> `INFO`), renders announcement detail modal on click, fetches `GET /api/emergency-contacts` with `tel:` / `mailto:` links, runs 2.5s hero slideshow timer, and checks `/api/auth/me`.
8. **Backend processing:** `ResponderOpsController.announcements(null)` calls `SafetyAnnouncementService.visibleFor(null)` returning active, unexpired announcements where `target_role IS NULL`. `EmergencyContactController.list(...)` returns active contacts ordered by `priority_order ASC, name ASC`.
9. **Related API endpoints:** `GET /api/announcements`, `GET /api/emergency-contacts`, `GET /api/auth/me`.
10. **Database tables involved:** `safety_announcements`, `campus_locations`, `emergency_contacts`, `users`.
11. **Authorization requirements:** Public (`permitAll()` in `SecurityConfig`).
12. **Expected output & behavior:** Urgent announcements display red urgent highlight badges/borders; clicking `View details` opens the full modal; clicking `Call now` invokes the device dialer via `tel:`.
13. **Error handling:** If `/api/announcements` or `/api/emergency-contacts` fails, clean fallback card message is rendered without crashing page scripts.
14. **Security considerations:** `esc()` HTML-escapes all API fields before DOM insertion; `sanitizeTel()` strips unsafe characters from `tel:` links; internal role-targeted announcements (`target_role != null`) and inactive/expired notices are filtered out server-side.

---

### 1.2 Login Page (`/login.html`)
1. **Page name:** Sign In (`login.html` + `js/pages/login.js`)
2. **Purpose:** Authenticate existing `USER`, `OFFICER`, or `ADMIN` accounts via Spring Security form login, or sign in / create a `USER` account via Google OAuth2 (OIDC) when configured.
3. **Target user/role:** Unauthenticated registered users and new verified Google `USER` accounts.
4. **Main interface components:** Login card with email, password (show/hide toggle), `Continue with Google` button (`/oauth2/authorization/google`), status banners (`?idle=1`, `?expired=1`, `?out=1`, `?registered=1`, `?reset=1`, `?googleLink=required`, `?googleError=...`), and links to Register and Forgot Password.
5. **Available buttons/actions:** `Sign in`, `Continue with Google`, password visibility toggle, navigation links (`Create account`, `Forgot password`).
6. **Form fields & validation:** `email` (required), `password` (required). Client-side checks non-empty; server handles credential verification & lockouts.
7. **Frontend functionality:** Automatically redirects already-signed-in visitors via `/api/auth/me` to role dashboard (`HOME[role]`). Submits `POST /api/auth/login` (`application/x-www-form-urlencoded`) after acquiring `XSRF-TOKEN` via `ensureCsrf()`. Maps Google OAuth2 query codes (`not_configured`, `account_inactive`, `unverified_email`, `missing_email`, `missing_subject`, `staff_link_not_allowed`, `google_account_conflict`, `access_denied`, `oauth2_failed`) to safe user messages.
8. **Backend processing:** Form login uses `LoginRateLimiter` (max 5 failed attempts -> HTTP `429`), `UserDetailsServiceImpl` (rejects inactive or Google-only passwordless accounts with generic error), BCrypt verification, session creation (`JSESSIONID`), pending Google link completion when present, and JSON response `{authenticated, role[, googleLinked]}`. Google OAuth2 uses `GoogleOAuth2UserService` with `GoogleOidcUserPrincipal`, redirecting to the user's role dashboard on success or `/login.html?googleError=...` / `/login.html?googleLink=required` on failure.
9. **Related API endpoints:** `GET /api/auth/csrf`, `POST /api/auth/login`, `GET /oauth2/authorization/google`, `GET /login/oauth2/code/google`, `GET /api/auth/me`.
10. **Database tables:** `users`, `audit_logs`.
11. **Authorization:** Public (`permitAll()`).
12. **Expected output:** HTTP `200` (form login) or `302` (Google OAuth2) redirects browser to `/user/dashboard.html`, `/officer/dashboard.html`, or `/admin/dashboard.html`.
13. **Error handling:** `401` displays invalid credentials; `429` displays temporary lockout timer; `?googleError=not_configured` displays a graceful fallback message when Google OAuth2 credentials are unset; clears password field on failure.
14. **Security considerations:** CSRF token required on form login; passwords verified via `BCryptPasswordEncoder`; rate-limited against brute-force attacks; Google accounts never auto-link by email alone and never escalate beyond `Role.USER`.

---

### 1.3 Registration Page (`/register.html`)
1. **Page name:** Create Account (`register.html` + `js/pages/register.js`)
2. **Purpose:** Allow students, lecturers, and staff to self-register for a `USER` reporter account.
3. **Target user/role:** Prospective `USER` accounts.
4. **Main interface components:** Auth hero panel + registration card with role/position selector, email, optional phone, optional full name, password + confirmation inputs.
5. **Available buttons/actions:** `Create account`, password toggles, links to `Sign in`, `Home`.
6. **Form fields & validation:**
   - `job` (`STUDENT`, `LECTURER`, `OTHER`): required.
   - `fullName`: optional (2–100 chars if provided; derived from email local-part if blank).
   - `email`: required, `@Email`, max 150 chars, unique.
   - `phone`: optional, live-filtered via `enforcePhoneInput` & `PhoneValidator` (**maximum 12 digits**, 7–12 digits when present).
   - `password`: 5–72 chars matching `^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{5,72}$`.
   - `confirmPassword`: must match `password`.
7. **Frontend functionality:** Real-time digit limit enforcement preventing >12 digits; inline `.field-error` mapping.
8. **Backend processing:** `AuthController.register` -> `UserService.register` hashes password with BCrypt, forces role `Role.USER`, sets `AccountStatus.ACTIVE`, records audit log.
9. **Related API endpoints:** `GET /api/auth/csrf`, `POST /api/auth/register`.
10. **Database tables:** `users`, `audit_logs`.
11. **Authorization:** Public self-registration (`permitAll()`), always assigns `Role.USER` (cannot register as `OFFICER` or `ADMIN`).
12. **Expected output:** HTTP `201 Created`, redirects to `/login.html?registered=1`.
13. **Error handling:** `400` validation errors mapped per field (`errors.phone`, `errors.email`, `errors.password`), `409 Conflict` if email already registered.
14. **Security considerations:** Role privilege escalation prevented server-side; phone numbers >12 digits blocked on both client and server (`@ValidPhone`).

---

### 1.4 Password Recovery Page (`/forgot-password.html`)
1. **Page name:** Reset Password (`forgot-password.html` + `js/pages/forgot-password.js`)
2. **Purpose:** Two-step password recovery using a 6-digit email verification code or direct email link.
3. **Target user/role:** Registered users who forgot their password.
4. **Main interface components:** Step 1 (request reset code by email) and Step 2 (enter email, 6-digit code, new password, confirm password).
5. **Available buttons/actions:** `Send reset code`, `Reset password`, switch between Step 1 & Step 2, `Sign in`.
6. **Form fields & validation:** `email` (valid email), `code` (6 digits), `newPassword` (5–72 chars with upper, lower, digit), `confirmPassword` (matches `newPassword`).
7. **Frontend functionality:** Supports deep-linked URL params (`?email=...&code=...`), enforces password complexity before submit.
8. **Backend processing:** `UserService.requestPasswordReset` creates SHA-256 hashed 6-digit token in `password_reset_tokens` (15-min expiry) and dispatches email. `confirmPasswordReset` validates token hash, attempts limit, updates password hash, increments `session_version`, sends confirmation email.
9. **Related API endpoints:** `POST /api/auth/forgot-password`, `POST /api/auth/reset-password`.
10. **Database tables:** `users`, `password_reset_tokens`, `audit_logs`.
11. **Authorization:** Public (`permitAll()`).
12. **Expected output:** Uniform non-enumerating success message on Step 1; password updated and redirect to `/login.html?reset=1` on Step 2.
13. **Error handling:** Rejects expired/invalid/exhausted codes with `400 Bad Request`.
14. **Security considerations:** Token stored as SHA-256 hash (not plaintext), attempt counter prevents guessing, `session_version` bump invalidates all existing sessions immediately.

---

### 1.5 Incident Submission / Anonymous Reporting Page (`/user/submit-incident.html`)
1. **Page name:** Submit Incident / Anonymous Report (`user/submit-incident.html` + `js/pages/submit-incident.js`)
2. **Purpose:** Dual-mode reporting form supporting both **authenticated `USER` submissions** and **unauthenticated anonymous campus submissions**.
3. **Target user/role:** Anonymous Visitors (unauthenticated) or signed-in `USER` accounts (`OFFICER`/`ADMIN` sessions redirected to their dashboards).
4. **Main interface components:** Public black header/footer when unauthenticated (or App Shell sidebar when signed in `USER`), anonymous mode banner/checkbox, Category select, BiT Campus Zone presets + Location text, GPS geolocation detector + Google Maps link/coord parser, Date/Time picker, Urgent toggle, Description textarea, 3-photo drag-and-drop uploader (`JPG`/`PNG`, max 5 MB each), Anonymous confirmation screen showing generated Reference ID (`INC-XXXXXX`).
5. **Available buttons/actions:** `Detect my GPS location`, `Submit report` / `Submit anonymously`, `Remove photo`, `Submit another anonymous report`.
6. **Form fields & validation:**
   - `categoryId`: required active category.
   - `location`: required, 3–200 chars.
   - `incidentDatetime`: required ISO timestamp (must not be in the future beyond tolerance).
   - `description`: required, 10–5000 chars.
   - `latitude` / `longitude`: optional pair (`-90..90`, `-180..180`; both required if either provided).
   - `urgent`: boolean (escalates priority to `CRITICAL` for staff triage and sends urgent SMS/email to admins).
   - `anonymous`: boolean (automatically `true` for unauthenticated visitors; optional toggle for authenticated `USER`).
   - `images`: up to 3 files, `image/jpeg` or `image/png`, <=5 MB each.
7. **Frontend functionality:** Calls `/api/auth/me` silently to detect whether visitor is anonymous or signed-in `USER`; mounts public shell if anonymous; fetches `/api/categories` and `/api/campus-locations`; previews photos; handles multipart `FormData` POST.
8. **Backend processing:** Unauthenticated -> `POST /api/incidents/anonymous` -> `IncidentService.createAnonymous` sets `reporter = null`, `anonymous = true`, verifies image magic bytes via `ImageStorageService`, persists incident + updates + notifications + urgent SMS alerts. Authenticated -> `POST /api/incidents` -> `IncidentService.create`.
9. **Related API endpoints:** `GET /api/categories`, `GET /api/campus-locations`, `GET /api/campus-locations/nearest`, `POST /api/incidents/anonymous`, `POST /api/incidents`.
10. **Database tables:** `incidents`, `incident_categories`, `incident_images`, `incident_updates`, `notifications`, `audit_logs`.
11. **Authorization:** Anonymous submission allowed for anyone (`permitAll()`); authenticated endpoint restricted to `USER`.
12. **Expected output:** Anonymous submission renders success card with tracking reference (`INC-000xxx`); authenticated submission redirects to `/user/incident-details.html?id={uuid}`.
13. **Error handling:** Maps validation fields (`categoryId`, `location`, `description`, `images`), rejects invalid file headers or oversized photos with HTTP `400`.
14. **Security considerations:** Server verifies actual file magic bytes (`FF D8 FF` / `89 50 4E 47`) regardless of extension; anonymous reports never record reporter ID (`reporter_id = NULL`), IP, or identifying metadata on the incident row.

---

## 2. Shared Authenticated Pages

### 2.1 Campus Safety Hub (`/safety.html`)
- **Purpose:** Authenticated portal view of active announcements (including role-targeted notices), emergency contacts, BiT campus zones with Google Maps links, and "Find nearest campus zone" GPS lookup.
- **Target role:** `USER`, `OFFICER`, `ADMIN`.
- **API Endpoints:** `GET /api/announcements`, `GET /api/emergency-contacts`, `GET /api/campus-locations`, `GET /api/campus-locations/nearest?lat=...&lng=...`.
- **DB Tables:** `safety_announcements`, `emergency_contacts`, `campus_locations`.

### 2.2 Notifications (`/notifications.html`)
- **Purpose:** Paginated inbox of incident and workflow notifications with unread filter, per-item mark-read/delete, mark-all-read, and delete-all (with confirmation modal).
- **Target role:** `USER`, `OFFICER`, `ADMIN`.
- **API Endpoints:** `GET /api/notifications`, `GET /api/notifications/unread-count`, `POST /api/notifications/{id}/read`, `POST /api/notifications/read-all`, `DELETE /api/notifications/{id}`, `DELETE /api/notifications`.
- **DB Tables:** `notifications`.

### 2.3 My Profile (`/profile.html`)
- **Purpose:** Edit display name and 12-digit phone number; change own password (requiring current password, auto-invalidating sessions).
- **Target role:** `USER`, `OFFICER`, `ADMIN`.
- **Validation:** `fullName` (2–100 chars), `phone` (`enforcePhoneInput` + `PhoneValidator`, max 12 digits), `newPassword` (regex-validated + matching confirmation).
- **API Endpoints:** `GET /api/profile`, `PUT /api/profile`, `PUT /api/profile/password`.
- **DB Tables:** `users`, `audit_logs`.

---

## 3. Student / Staff (`USER`) Pages

### 3.1 Student Dashboard (`/user/dashboard.html`)
- **Purpose:** Personal safety summary showing KPI cards (`My reports`, `Waiting`, `In handling`, `Finished`), donut chart by status, and Recent Reports table.
- **Role:** `USER`.
- **API Endpoints:** `GET /api/dashboard`.
- **Security:** Scoped server-side strictly to non-anonymous incidents owned by caller (`reporter_id = current_user.id AND is_anonymous = false`); Priority labels are redacted from `USER` view.

### 3.2 My Reports (`/user/my-reports.html`)
- **Purpose:** Searchable, paginated table of a user's own non-anonymous reports (`list-page.js` + `incident-list.js`).
- **Role:** `USER`.
- **Filters:** Search `q`, `status`, `categoryId`, `from`, `to`, `sort` (`newest`, `oldest`, `updated`).
- **API Endpoints:** `GET /api/incidents`, `GET /api/categories`.

### 3.3 Student Report Details (`/user/incident-details.html`)
- **Purpose:** Detailed incident view for the reporter: 6-step status stepper, incident info, Google Maps link, supporting photo gallery + lightbox, reporter progress timeline, public comment thread (`incident-collab.js`), witness listing, and post-resolution Feedback Rating form (`1–5` stars + speed rating + comment once `RESOLVED` or `CLOSED`).
- **Role:** `USER`.
- **API Endpoints:** `GET /api/incidents/{id}`, `GET /api/incidents/{id}/images/{imageId}`, `GET/POST/PUT/DELETE /api/incidents/{id}/comments`, `GET /api/incidents/{id}/witnesses`, `GET/POST /api/incidents/{id}/feedback`.

---

## 4. Security Officer (`OFFICER`) Pages

### 4.1 Officer Dashboard (`/officer/dashboard.html`)
- **Purpose:** Displays assigned incident counts (`Assigned to me`, `To handle`, `Critical open`, `Completed`), Latest Assignments table, and Status / Priority donut charts.
- **Role:** `OFFICER`.
- **API Endpoints:** `GET /api/dashboard`.
- **Security:** Scoped strictly to `assigned_officer_id = officer.id`.

### 4.2 Assigned Incidents (`/officer/assigned-incidents.html`)
- **Purpose:** Filterable/paginated list of incidents assigned to the logged-in officer (`list-page.js` + `incident-list.js`), including Priority filter.
- **Role:** `OFFICER`.
- **API Endpoints:** `GET /api/incidents`, `GET /api/categories`.

### 4.3 Officer Incident Details, Status & Resolution (`/officer/incident-details.html`)
- **Purpose:** Full investigative workspace for assigned officers: incident info, Google Maps link, evidence gallery, assignment history, SLA badge, status actions (`Start work`: `ASSIGNED -> IN_PROGRESS`; `Mark completed for review`: `IN_PROGRESS -> RESOLVED` with mandatory resolution note + confirmation modal), internal/public notes, comments, evidence chain-of-custody notes, witness records, and escalation requests to admins.
- **Role:** `OFFICER`.
- **API Endpoints:** `GET /api/incidents/{id}`, `POST /api/incidents/{id}/status`, `POST /api/incidents/{id}/updates`, `/comments`, `/evidence`, `/witnesses`, `/escalations`, `/sla`.

### 4.4 Officer Shifts & Devices (`/officer/shifts.html`)
- **Purpose:** View currently on-duty officers, check in (`SCHEDULED -> ACTIVE`) or complete (`ACTIVE -> COMPLETED`) scheduled patrol shifts, register responder devices (`ANDROID`, `IOS`, `WEB`, `RADIO`), send device heartbeats (`Ping`), and deactivate devices.
- **Role:** `OFFICER` (also accessible to `ADMIN`).
- **API Endpoints:** `GET /api/shifts`, `GET /api/shifts/on-duty`, `PATCH /api/shifts/{shiftId}/status`, `GET/POST /api/devices`, `POST /api/devices/{deviceId}/heartbeat`, `DELETE /api/devices/{deviceId}`.
- **DB Tables:** `responder_shifts`, `responder_devices`, `campus_locations`.

---

## 5. Administrator (`ADMIN`) Pages

### 5.1 Admin Dashboard (`/admin/dashboard.html`)
- **Purpose:** Executive safety overview featuring 4 KPI tiles, 3 charts (By Status, By Priority, By Category), Latest Reports table, Monthly Trend column chart, Officer Workload table, and **Complete System Excel (`.xlsx`) Export** download button.
- **Role:** `ADMIN`.
- **Actions:** `Export Excel (.xlsx)` (`GET /api/admin/export/excel`), `Manage incidents` (`/admin/incidents.html`).
- **API Endpoints:** `GET /api/dashboard`, `GET /api/admin/export/excel`.

### 5.2 Incident Management & Export (`/admin/incidents.html`)
- **Purpose:** Full searchable/filterable incident table with Admin controls: **Export Excel (.xlsx)** (multi-sheet filtered workbook), **Export CSV** (filtered CSV marking `exported_at`), **Delete exported** (bulk delete matching exported reports with confirmation), and per-row Delete for previously exported incidents.
- **Role:** `ADMIN`.
- **Filters:** `q`, `status`, `priority`, `categoryId`, `officerId`, `from`, `to`, `sort`, `unassigned`.
- **API Endpoints:** `GET /api/incidents`, `GET /api/admin/export/excel`, `GET /api/admin/incidents/export`, `DELETE /api/admin/incidents/{id}`, `DELETE /api/admin/incidents/exported`.

### 5.3 Admin Incident Details & Reopen Workflow (`/admin/incident-details.html`)
- **Purpose:** Complete incident command center: view reporter info (showing `Anonymous` badge with hidden identity when anonymous), view status stepper & full update timeline (with status badges on updates), assignment history table, officer assignment/reassignment form, priority & category triage dropdowns, workflow status buttons (`Start review`, `Close incident`, `Send back for rework`, and **`Reopen report`** on `CLOSED` incidents with mandatory reason + confirmation modal), evidence verification, escalation acknowledgment, witness CRUD, and exported-incident deletion.
- **Role:** `ADMIN`.
- **API Endpoints:** `GET /api/incidents/{id}`, `POST /api/incidents/{id}/status`, `POST /api/incidents/{id}/reopen`, `POST /api/incidents/{id}/assign`, `PUT /api/incidents/{id}/priority`, `PUT /api/incidents/{id}/category`, `POST /api/incidents/{id}/updates`, `/evidence/{id}/verify`, `/escalations/{id}/acknowledge`, `/delete`.

### 5.4 User Management (`/admin/users.html`)
- **Purpose:** Manage all Student/Staff (`USER`), Security Officer (`OFFICER`), and Administrator (`ADMIN`) accounts in one searchable, paginated directory.
- **Role:** `ADMIN`.
- **Actions:** Create user/officer/admin account, Edit profile/role/position/phone (with 12-digit enforcement), Change password directly, Send password reset email, Activate/Deactivate account (cannot deactivate self).
- **API Endpoints:** `GET/POST /api/admin/users`, `PUT /api/admin/users/{id}`, `PATCH /api/admin/users/{id}/status`, `PUT /api/admin/users/{id}/password`, `POST /api/admin/users/{id}/password-reset-email`.

### 5.5 Incident Categories (`/admin/categories.html`)
- **Purpose:** Create, edit, activate/deactivate, and safely delete unused incident categories.
- **Role:** `ADMIN`.
- **API Endpoints:** `GET/POST /api/admin/categories`, `PUT/DELETE /api/admin/categories/{id}`.

### 5.6 Campus Operations & Audit (`/admin/operations.html` + `js/pages/admin-ops.js`)
Unified 7-tab administration console:
1. **Announcements Tab:** Publish, Edit, Publish/Unpublish toggle, manage expiration timestamp (`expiresAt`), set severity (`INFO`/`WARNING`/`URGENT`) & audience, and Delete (with confirmation) safety announcements.
2. **Campus Locations Tab:** Add BiT buildings/zones with GPS coordinates and deactivate zones.
3. **Emergency Contacts Tab:** Add, Edit, Activate/Deactivate, and Delete (with confirmation) emergency contacts with 12-digit primary & alternate phone validation.
4. **SLA Policies & Breaches Tab:** Monitor active SLA resolution breaches / due escalations, create and delete SLA response/escalation/resolution thresholds.
5. **Shifts & Devices Tab:** Schedule officer patrol shifts across campus zones, cancel scheduled shifts, inspect active responder devices.
6. **Email & SMS Alerts Tab:** Inspect live masked configuration status (`GET /api/admin/notifications/channels`) for Mail & SMS providers, and send a live diagnostic **Test SMS** (`POST /api/admin/notifications/test-sms`, 12-digit validated) surfacing exact AfroMessage/Twilio/Webhook responses.
7. **Audit Logs Tab:** Filterable immutable audit log table (`q`, `action`, `entityType`, pagination).

---

## 6. Implementation Coverage Notes (Transparent Inventory)
In accordance with strict factual documentation requirements, note how the following logical concepts from high-level design specs map to the actual implemented files:
- **Officer Management:** Officers are managed alongside Students and Admins inside [`/admin/users.html`](../src/main/resources/static/admin/users.html) (filtered by `Role = Security Officer`) and assigned shifts in [`/admin/operations.html`](../src/main/resources/static/admin/operations.html) (`Shifts & Devices` tab), rather than a separate HTML page.
- **Department Management:** There is **no** separate `departments` database table or standalone Departments page. Department names are stored on `emergency_contacts.department` (managed in the Emergency Contacts tab) and campus physical zones/buildings are stored in `campus_locations` (managed in the Campus Locations tab).
- **System Settings Page:** There is **no** GUI page that writes server-side settings to disk; environment configuration lives in `application.yaml` / `.env` / OS environment variables, while runtime channel health diagnostics and Test SMS reside in the **Email & SMS Alerts** tab of `/admin/operations.html`.
- **Announcements, Emergency Contacts, Audit Logs, Excel Export:** These do **not** exist as 4 separate `.html` pages—they are integrated into `/admin/operations.html` (tabs), `/admin/dashboard.html` (Excel export button), and `/admin/incidents.html` (filtered Excel/CSV export buttons), plus public display on `/index.html`.
