# Section I: Testing Documentation

## 1. Automated Test Architecture
Tests reside under `src/test/java/com/bahrdar_university/incident_reporting_system/` and execute on JUnit 5 + Mockito + Spring Boot `@WebMvcTest` (`MockMvc` with real `SecurityConfig` and `GlobalExceptionHandler`).

### Test Suites Included
| Category | Test Classes | Scope |
| :--- | :--- | :--- |
| **Domain & Policy** | `WorkflowPolicyTest`, `ExtendedEntitiesDomainTest` | Status transition matrix, reopening `CLOSED` reports, mandatory note rules, Haversine distance, SLA thresholds, announcement expiry/role visibility |
| **Validation & Security** | `PhoneValidatorTest`, `AccessPolicyTest`, `LoginRateLimiterTest`, `CsvUtilTest`, `GoogleOAuth2UserServiceTest` | 12-digit phone enforcement, object-level 404/403 visibility rules, anonymous hiding, 5-attempt rate limiting, CSV formula injection protection, Google OIDC `sub` matching, verified-email linking for existing `USER`/`OFFICER`/`ADMIN` with role & password preservation, unverified/missing/inactive rejection, conflicting `sub` rejection |
| **Service Unit Tests** | `IncidentServiceTest`, `UserServiceTest`, `NotificationServiceTest`, `EmailNotificationServiceTest`, `SmsNotificationServiceTest`, `ImageStorageServiceTest`, `SafetyAnnouncementServiceTest`, `AdminExcelExportServiceTest` | Report creation, anonymous submission, reopen workflow, Excel `.xlsx` ZIP/XML generation & secret exclusion, public/private announcement filtering, AfroMessage/Twilio/Webhook SMS & Email providers |
| **HTTP Security & API Slices** | `SecurityAndExceptionHandlingTest`, `PublicAndAdminEndpointsSecurityTest` | Unauthenticated `401`, RBAC `403`, rate limit `429`, CSRF enforcement, graceful Google OAuth2 `not_configured` redirect & pending-link completion after password login, `/api/incidents/anonymous`, `/api/announcements`, `/api/emergency-contacts`, `/api/admin/export/excel`, `/api/incidents/{id}/reopen`, JSON error schema |
| **Full DB Integration** | `IncidentReportingSystemApplicationTests`, `EndToEndWorkflowTest`, `ExtendedFeaturesIntegrationTest` | Full Spring Boot + PostgreSQL Flyway context (`@SpringBootTest`, requires live PostgreSQL or Docker Testcontainers matching configured datasource credentials) |

---

## 2. Verification Matrix (Manual & Automated)
1. **Phone Number Validation:** Enforced on frontend (`enforcePhoneInput` / `validatePhone` in `ui.js`) and backend (`PhoneValidatorTest`, `@ValidPhone` returning HTTP `400` in `SecurityAndExceptionHandlingTest`).
2. **Anonymous Incident Reporting:** Tested end-to-end across `IncidentServiceTest` (`reporter = null`, `isAnonymous = true`, hidden reporter in `Admin` view), `SecurityAndExceptionHandlingTest` (`POST /api/incidents/anonymous` returns `201`), and `AccessPolicyTest`.
3. **Incident Reopen Workflow:** Tested in `WorkflowPolicyTest` (`ADMIN`: `CLOSED -> UNDER_REVIEW` allowed with mandatory note; `OFFICER`: forbidden) and `IncidentServiceTest` (clears `closedAt`, appends timeline entries without deleting prior updates, notifies reporter/officer/admins).
4. **Admin Multi-Sheet Excel (`.xlsx`) Export:** Tested in `AdminExcelExportServiceTest` (verifies ZIP entries, all 13 worksheets, `"Anonymous"` redaction, XML-escaped formula neutralization, zero password hashes/secrets, audit log recording) and `PublicAndAdminEndpointsSecurityTest` (rejects unauthenticated with `401` and `OFFICER` with `403`, serves `.xlsx` attachment to `ADMIN`).
5. **Public Announcements & Emergency Contacts:** Tested in `SafetyAnnouncementServiceTest` (`visibleFor(null)` returns only active unexpired public notices) and `PublicAndAdminEndpointsSecurityTest` (`GET /api/announcements` and `GET /api/emergency-contacts` succeed without authentication).
6. **SMS & Email Notification Integration:** Tested in `SmsNotificationServiceTest` (AfroMessage `acknowledge=success` vs error handling, Twilio, Webhook, phone normalization) and `EmailNotificationServiceTest` (SMTP, Brevo, Webhook).
7. **Google OAuth2 Login & Linking:** Tested in `GoogleOAuth2UserServiceTest` (10 tests: new verified Google user -> `Role.USER`, returning user matched by `sub`, unverified/missing claims/inactive rejected, existing active `USER`/`OFFICER`/`ADMIN` accounts link by exact verified email while preserving roles and passwords, inactive email match rejected, conflicting `sub` rejected, TTL expiry enforced), `UserServiceTest` (passwordless Google account cannot call `changePassword`), and `SecurityAndExceptionHandlingTest` (unconfigured `/oauth2/authorization/google` redirects to `/login.html?googleError=not_configured`; pending link completes after form login).
8. **Frontend Syntax Validation:** All ES6 JavaScript modules verified with `node --check` (`0` syntax errors).

---

## 3. Running Tests

```powershell
# Run full unit + WebMvcTest + PostgreSQL @SpringBootTest suite (requires PostgreSQL or Docker)
mvn -B test
```

> **Note:** On Windows, if `mvn` is not on `PATH`, invoke IntelliJ IDEA's bundled Maven (`<IntelliJ>\plugins\maven-plugin\lib\maven3\bin\mvn.cmd`) or restore `.mvn/wrapper/maven-wrapper.properties` to use `.\mvnw.cmd`. Surefire reports are generated under `target/surefire-reports/`.

---

## 4. Latest Verified Maven Surefire Run Results (2026-12-22)
| Check | Scope | Result | Notes |
| :--- | :--- | :--- | :--- |
| **Maven Compile & Test-Compile** (`mvn -B test`) | 139 main Java files, 21 test Java files | **PASS (`BUILD SUCCESS`)** | Compiled with `javac [debug parameters release 21]` |
| **Complete Surefire Suite** | 20 test classes (unit + `@WebMvcTest` + PostgreSQL `@SpringBootTest`) | **80 / 80 PASS (0 failed, 0 errors, 0 skipped)** | Includes Flyway `V1`–`V3` migration & validation on PostgreSQL 18.7, `GoogleOAuth2UserServiceTest` (10/10), `SecurityAndExceptionHandlingTest` (10/10), `PublicAndAdminEndpointsSecurityTest` (2/2), `UserServiceTest` (7/7), `IncidentServiceTest` (8/8), `EndToEndWorkflowTest` (1/1), `ExtendedFeaturesIntegrationTest` (1/1), `IncidentReportingSystemApplicationTests` (1/1) |
| **Frontend JS Syntax (`node --check`)** | All `.js` modules under `src/main/resources/static/js/` | **PASS (`0` errors)** | Verified zero ES6 syntax errors |
