# BiT UCSIRS — ሙሉ የባክ ኤንድ ሰነድ (Backend API Documentation)

> **Bahir Dar Institute of Technology (BiT) — University Campus Incident Reporting System**  
> **ቴክኖሎጂ:** Spring Boot 3.4.5 · Java 21 · Spring Security · Spring Data JPA · PostgreSQL · Flyway · OpenAPI / Swagger UI

---

## 1. አጠቃላይ መግቢያ (System Overview)

ይህ ፕሮጀክት ለባህር ዳር ዩኒቨርሲቲ ቴክኖሎጂ ኢንስቲትዩት (**BiT**) የተዘጋጀ **Backend REST API** ሲስተም ነው። የግቢ የደህንነት እና የንብረት ጉዳዮችን (Incidents) መመዝገብ፣ መገምገም፣ ለኦፊሰር መመደብ፣ ማስረጃ እና ውይይት መከታተል፣ SLA መለካት እና ወደ Excel (CSV) ካወጡ በኋላ ማጽዳትን ያስተዳድራል።

- **Base URL:** `http://localhost:8081` (`SERVER_PORT` environment variable ካልተቀየረ)
- **Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **OpenAPI JSON:** `http://localhost:8081/v3/api-docs`
- **Database:** PostgreSQL (`jdbc:postgresql://localhost:5432/incident_reporting_db`)
- **Schema Validation:** `spring.jpa.hibernate.ddl-auto=validate` (ሁሉም ሰንጠረዦች በ Flyway migrations `V1` ይፈጠራሉ)

---

## 2. የፓኬጅ አወቃቀር (Architecture)

```text
src/main/java/com/bahrdar_university/incident_reporting_system/
├── IncidentReportingSystemApplication.java   ← ዋናው Spring Boot መነሻ
├── business/
│   ├── config/        ← DataInitializer (default seed), OpenApiConfig
│   ├── controller/    ← REST Controllers (/api/**)
│   ├── dto/           ← Java Records (Request/Response DTOs + Validation)
│   ├── entity/        ← 19 JPA Entities
│   ├── enums/         ← Role, Job, IncidentStatus, Priority, UpdateType, ShiftStatus, ወዘተ
│   ├── exception/     ← ApiException + GlobalExceptionHandler (统一 JSON errors)
│   ├── mapper/        ← IncidentMapper
│   ├── model/         ← ImageContent, StoredImage, ValidatedImage
│   ├── policy/        ← WorkflowPolicy (የሁኔታ ለውጥ ህጎች)
│   ├── repository/    ← Spring Data JPA Repositories + Specifications
│   ├── service/       ← interfaces/ እና impl/ (Business Logic)
│   └── util/          ← CsvUtil
└── security/          ← SecurityConfig, AuthController, AccessPolicy, ActiveAccountFilter,
                          LoginRateLimiter, UserDetailsServiceImpl, UserPrincipal, CurrentUser
```

---

## 3. ሚናዎች (`Role`)፣ ሥራዎች (`Job`) እና የምዝገባ ህጎች

### 3.1 ሚናዎች (`Role`)
| Role | መግለጫ | ዋና ሥልጣን |
|---|---|---|
| `USER` | ተማሪ፣ መምህር ወይም ሌላ የግቢ አባል | በራሱ ይመዘገባል (`POST /api/auth/register`)፣ ሪፖርት ያቀርባል፣ የራሱን ሪፖርት ይከታተላል፣ comment/witness ይጨምራል፣ ከተፈታ በኋላ feedback ይሰጣል |
| `OFFICER` | የግቢ ጥበቃ/ደህንነት ኦፊሰር | **በ `ADMIN` ብቻ ይመዘገባል**፤ የተመደቡለትን ሪፖርቶች ይሠራል (`IN_PROGRESS` → `RESOLVED`)፣ evidence/escalation/shift/device ይመዘግባል |
| `ADMIN` | የሲስተም አስተዳዳሪ | ሁሉንም ሪፖርቶች ያያል፣ `OFFICER` እና `ADMIN` ይፈጥራል፣ ሪፖርት ይመድባል፣ priority/category ያስተካክላል፣ `CLOSED` ያደርጋል፣ CSV export አድርጎ ያጠፋል፣ SLA/Audit/Locations/Announcements ያስተዳድራል |

### 3.2 `Job` ዓምድ (በ `users` ሰንጠረዥ)
| Job | መግለጫ |
|---|---|
| `STUDENT` | ተማሪ |
| `LECTURER` | መምህር / ሌክቸረር |
| `OTHER` | ሌላ የግቢ ሰራተኛ ወይም ባለድርሻ |

### 3.3 የምዝገባ ህጎች (`POST /api/auth/register` vs `POST /api/admin/users`)
- **Public Self-Registration (`POST /api/auth/register`):**
  - Login አያስፈልገውም (`permitAll`)።
  - Form fields: `job` (`STUDENT` | `LECTURER` | `OTHER` — ግዴታ), `email` (ግዴታ), `password` (ግዴታ), እንዲሁም በአማራጭ `fullName`, `confirmPassword`, `phone`።
  - ሚናው ሁልጊዜ **`Role.USER`** ነው። `role: "OFFICER"` ወይም `"ADMIN"` ለመላክ ከተሞከረ `403 Forbidden` ይመልሳል።
- **Admin Registration (`POST /api/admin/users`):**
  - `ADMIN` ብቻ ይፈቀድለታል። `OFFICER`, `ADMIN` ወይም `USER` መፍጠር ይችላል።
- **የኢሜይል ዶሜን ህግ:** `@bdu.edu.et` ወይም `@bahrdar.edu.et` (በ `ucsirs.auth.allowed-email-domains` የሚዋቀር) መሆን አለበት።
- **የይለፍ ቃል ህግ (`PASSWORD_RULE`):** 5–72 ቁምፊዎች፤ ቢያንስ አንድ ትልቅ ፊደል (`A-Z`)፣ አንድ ትንሽ ፊደል (`a-z`) እና አንድ ቁጥር (`0-9`) መያዝ አለበት።

---

## 4. Security, CSRF, Session እና Rate Limiting

1. **CSRF Protection:** Cookie-based (`XSRF-TOKEN` cookie / `X-XSRF-TOKEN` header)። ማንኛውም `POST`, `PUT`, `PATCH`, `DELETE` ጥሪ ከመደረጉ በፊት `GET /api/auth/csrf` በመጥራት token መውሰድ አለበት።
2. **Login (`POST /api/auth/login`):** `application/x-www-form-urlencoded` (`email`, `password`) ይቀበላል። ሲሳካ `{"authenticated": true, "role": "USER"}` (ወይም `OFFICER` / `ADMIN`) ይመልሳል።
3. **Brute-Force Protection (`LoginRateLimiter`):** በተመሳሳይ IP/email 5 ተከታታይ የተሳሳተ የ login ሙከራ ካለ ለ 15 ደቂቃ `429 Too Many Requests` (`Retry-After` header ጋር) ያግዳል።
4. **Session Invalidation (`ActiveAccountFilter`):**
   - Session timeout: 15 ደቂቃ (`server.servlet.session.timeout=15m`)።
   - ተጠቃሚው ሲታገድ (`INACTIVE`) ወይም password ሲቀየር `sessionVersion` ስለሚጨምር የቆየው session ወዲያውኑ `401 Unauthorized` ይሆናል።
5. **Object-Level Authorization (`AccessPolicy`):**
   - `USER` የሌላ ሰው ሪፖርት ቢጠይቅ ወይም `OFFICER` ያልተመደበለትን ሪፖርት ቢጠይቅ መኖሩን ላለመግለጽ `404 Not Found` ይመልሳል።

---

## 5. የሪፖርት ሕይወት ዑደት (Incident Workflow)

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED : USER submits (POST /api/incidents)
    SUBMITTED --> UNDER_REVIEW : ADMIN starts review
    UNDER_REVIEW --> ASSIGNED : ADMIN assigns OFFICER
    ASSIGNED --> IN_PROGRESS : OFFICER starts work
    IN_PROGRESS --> RESOLVED : OFFICER resolves (note required)
    RESOLVED --> IN_PROGRESS : ADMIN sends back for rework (note required)
    RESOLVED --> CLOSED : ADMIN closes incident
```

### የሁኔታ ለውጥ እና ሌሎች ህጎች (`WorkflowPolicy`)
- **Images:** በአንድ ሪፖርት እስከ **3** JPG/PNG ምስሎች (እያንዳንዱ እስከ **5 MB**)፤ በ magic bytes + ImageIO ይፈተሻሉ።
- **Export-then-Delete (`V5`):**
  - `GET /api/admin/incidents/export` Excel-compatible UTF-8 BOM CSV ያወርዳል እና በተላኩት ሪፖርቶች ላይ `exported_at` ይመዘግባል።
  - `ADMIN` ሪፖርት ማጥፋት የሚችለው **ከ Export በኋላ ብቻ** ነው (`exported_at != null`)፤ ካልተላከ `409 Conflict` ይመልሳል። ሲጠፋ ተያያዥ child rows፣ የዲስክ ምስሎች ይጸዳሉ፣ `Notification.incident` detach ይደረጋል፣ እና `AuditLog` (`INCIDENT_DELETED`) ይመዘገባል።

---

## 6. ዳታቤዝ፣ Migrations (`V1`–`V6`) እና ER Diagram

### 6.1 Flyway Migrations (`src/main/resources/db/migration/`)
| Migration | ዓላማ |
|---|---|
| `V1__init.sql` | 7 ዋና ሰንጠረዦችን ይፈጥራል (`users`, `incident_categories`, `incidents`, `incident_images`, `incident_assignments`, `incident_updates`, `notifications`) |
| `V2__add_public_ids.sql` | ለ `users`, `incidents`, `incident_images`, `notifications` UUID `public_id` ዓምዶችን ይጨምራል |
| `V3__add_incident_gps.sql` | `incidents` ላይ `latitude` እና `longitude` ይጨምራል |
| `V4__add_extended_features.sql` | 12 ተጨማሪ ሰንጠረዦችን ይፈጥራል (`audit_logs`, `campus_locations`, `emergency_contacts`, `evidence_notes`, `incident_comments`, `incident_escalations`, `incident_feedback`, `incident_witnesses`, `responder_devices`, `responder_shifts`, `safety_announcements`, `sla_policies`) |
| `V5__add_incident_exported_at.sql` | `incidents.exported_at` ዓምድ ይጨምራል |
| `V6__rename_student_role_and_add_job.sql` | `STUDENT` ሚናን ወደ `USER` ያዘምናል፤ `users.job` (`STUDENT`, `LECTURER`, `OTHER`) ዓምድ እና check constraints ይጨምራል |
| `V7__add_sla_notification_flags.sql` | `incidents.sla_escalation_notified_at` እና `sla_breach_notified_at` ይጨምራል (ለ `@Scheduled` SLA monitor) |

### 6.2 ER Diagram (19 Entities)

```mermaid
erDiagram
    users ||--o{ incidents : "reports (reporter_id)"
    users ||--o{ incidents : "handles (assigned_officer_id)"
    incident_categories ||--o{ incidents : "categorizes (category_id)"
    incident_categories ||--o{ sla_policies : "optional category override"

    incidents ||--o{ incident_images : "has photos"
    incidents ||--o{ incident_assignments : "assignment history"
    incidents ||--o{ incident_updates : "timeline updates"
    incidents ||--o{ notifications : "triggers alerts"
    incidents ||--o{ incident_comments : "discussion thread"
    incidents ||--o{ evidence_notes : "chain of custody"
    incidents ||--o{ incident_escalations : "priority escalations"
    incidents ||--o| incident_feedback : "1-to-1 post-resolution rating"
    incidents ||--o{ incident_witnesses : "witness records"

    users ||--o{ incident_assignments : "officer_id / assigned_by"
    users ||--o{ incident_updates : "updated_by"
    users ||--o{ notifications : "recipient (user_id)"
    users ||--o{ incident_comments : "author_id"
    users ||--o{ evidence_notes : "recorded_by / verified_by"
    users ||--o{ incident_escalations : "escalated_by / escalated_to / acknowledged_by"
    users ||--o{ incident_feedback : "submitted_by"
    users ||--o{ incident_witnesses : "added_by"
    users ||--o{ audit_logs : "actor_id"
    users ||--o{ responder_devices : "owns devices (user_id)"
    users ||--o{ responder_shifts : "officer_id / created_by"
    users ||--o{ safety_announcements : "published_by"

    campus_locations ||--o{ responder_shifts : "patrol zone"
    campus_locations ||--o{ safety_announcements : "target area"
```

---

## 7. ሙሉ REST API Endpoints

### 7.1 Auth & Profile
| Method | Path | Access | መግለጫ |
|---|---|---|---|
| `GET` | `/api/auth/csrf` | Public | `XSRF-TOKEN` cookie ይሰጣል |
| `POST` | `/api/auth/register` | Public | Self-registration (`USER` role ብቻ፤ `job`, `email`, `password` + አማራጭ `fullName`, `confirmPassword`, `phone`) |
| `POST` | `/api/auth/login` | Public | Form login (`email`, `password`) → `{"authenticated": true, "role": "..."}` |
| `POST` | `/api/auth/logout` | Authenticated | Session ያቋርጣል |
| `GET` | `/api/auth/me` | Authenticated | የገባውን ተጠቃሚ `UserDto` ይመልሳል |
| `GET` | `/api/profile` | Authenticated | የራስ profile ማንበቢያ |
| `PUT` | `/api/profile` | Authenticated | የራስ `fullName` እና `phone` ማዘመኛ |
| `PUT` | `/api/profile/password` | Authenticated | የራስ password መቀየሪያ (sessionVersion ያሳድጋል) |

**ምሳሌ — Self Registration (`POST /api/auth/register`):**
```json
{
  "fullName": "Abebe Kebede",
  "job": "STUDENT",
  "email": "abebe@bdu.edu.et",
  "password": "Password1",
  "confirmPassword": "Password1",
  "phone": "+251911000000"
}
```

### 7.2 Incidents (Core + Export/Delete)
| Method | Path | Access | መግለጫ |
|---|---|---|---|
| `POST` | `/api/incidents` | `USER` | Multipart form (`categoryId`, `location`, `incidentDatetime`, `description`, `latitude?`, `longitude?`, `images[]`) |
| `GET` | `/api/incidents` | Authenticated | በ role ተገድቦ ፍለጋ እና pagination (`status`, `priority`, `categoryId`, `q`, `from`, `to`, `officerId`, `unassigned`, `sort`, `page`, `size`) |
| `GET` | `/api/incidents/{id}` | Authenticated | ዝርዝር (ለ `USER` internal notes/priority ይደበቃሉ) |
| `GET` | `/api/incidents/{id}/images/{imageId}` | Authenticated | የተያያዘ ምስል ማውረጃ |
| `POST` | `/api/incidents/{id}/status` | `OFFICER`, `ADMIN` | ሁኔታ መቀየሪያ |
| `POST` | `/api/incidents/{id}/assign` | `ADMIN` | ለ `OFFICER` መመደቢያ |
| `PUT` | `/api/incidents/{id}/priority` | `ADMIN` | `LOW` / `MEDIUM` / `HIGH` / `CRITICAL` መቀየሪያ |
| `PUT` | `/api/incidents/{id}/category` | `ADMIN` | ምድብ መቀየሪያ |
| `POST` | `/api/incidents/{id}/updates` | `OFFICER`, `ADMIN` | Progress note መጨመሪያ |
| `GET` | `/api/admin/incidents/export` | `ADMIN` | Excel CSV ማውረጃ (`exported_at` ይመዘግባል) |
| `DELETE` | `/api/admin/incidents/{id}` | `ADMIN` | Export የተደረገን ነጠላ ሪፖርት ማጥፊያ (`exported_at` ከሌለ `409`) |
| `DELETE` | `/api/admin/incidents/exported` | `ADMIN` | Filter የሚያሟሉ export የተደረጉ ሪፖርቶችን በጅምላ ማጥፊያ |

### 7.3 Incident Collaboration & SLA
| Method | Path | Access | መግለጫ |
|---|---|---|---|
| `GET/POST` | `/api/incidents/{incidentId}/comments` | Visible viewer | ውይይት ማንበብ/መጨመር (`internalOnly=true` ለ staff ብቻ) |
| `PUT/DELETE` | `/api/incidents/{incidentId}/comments/{commentId}` | Author / `ADMIN` | Comment ማስተካከል/ማጥፋት |
| `GET/POST` | `/api/incidents/{incidentId}/evidence` | `OFFICER`, `ADMIN` | Chain-of-custody evidence መመዝገብ |
| `POST` | `/api/incidents/{incidentId}/evidence/{evidenceId}/verify` | `ADMIN` | Evidence ማረጋገጥ |
| `GET/POST` | `/api/incidents/{incidentId}/escalations` | `OFFICER`, `ADMIN` | Priority escalation መላክ |
| `POST` | `/api/incidents/{incidentId}/escalations/{escalationId}/acknowledge` | `ADMIN` | Escalation መቀበል |
| `GET` | `/api/incidents/{incidentId}/feedback` | Visible viewer | የተሰጠ feedback ማንበብ |
| `POST` | `/api/incidents/{incidentId}/feedback` | `USER` (reporter) | `RESOLVED`/`CLOSED` ሲሆን 1–5 rating መስጠት |
| `GET/POST` | `/api/incidents/{incidentId}/witnesses` | Visible viewer | ምስክሮችን ማየት/መጨመር |
| `PUT` | `/api/incidents/{incidentId}/witnesses/{witnessId}` | `OFFICER`, `ADMIN` | የምስክር መረጃ/contacted ሁኔታ ማዘመን |
| `GET` | `/api/incidents/{incidentId}/sla` | `OFFICER`, `ADMIN` | የሪፖርቱን SLA deadline እና breach ሁኔታ ማየት |

### 7.4 Notifications
| Method | Path | Access | መግለጫ |
|---|---|---|---|
| `GET` | `/api/notifications` | Authenticated | የራስ notifications (`unreadOnly`, `page`, `size`) |
| `GET` | `/api/notifications/unread-count` | Authenticated | ያልተነበቡ ብዛት |
| `POST` | `/api/notifications/{id}/read` | Authenticated | አንዱን read ማድረግ |
| `POST` | `/api/notifications/read-all` | Authenticated | ሁሉንም read ማድረግ |
| `DELETE` | `/api/notifications/{id}` | Authenticated | የራስን አንድ notification ማጥፋት |
| `DELETE` | `/api/notifications` | Authenticated | የራስን ሁሉንም notifications ማጥፋት |

### 7.5 Dashboard, Categories, Campus Locations, Emergency Contacts & Announcements
| Method | Path | Access | መግለጫ |
|---|---|---|---|
| `GET` | `/api/dashboard` | Authenticated | በ role የተለየ የዳሽቦርድ ስታቲስቲክስ |
| `GET` | `/api/categories` | Authenticated | Active ምድቦች (`ADMIN` `?includeInactive=true` መጠቀም ይችላል) |
| `GET/POST/PUT/DELETE` | `/api/admin/categories` (`/{id}`) | `ADMIN` | ምድቦችን ማስተዳደር |
| `GET` | `/api/campus-locations` | Authenticated | የ BiT ግቢ ቦታዎች ዝርዝር |
| `GET` | `/api/campus-locations/nearest?latitude=...&longitude=...` | Authenticated | በ Haversine ቀመር ቅርቡን ቦታ መፈለግ |
| `GET/POST/PUT/DELETE` | `/api/admin/campus-locations` (`/{id}`) | `ADMIN` | የግቢ ቦታዎችን ማስተዳደር |
| `GET` | `/api/emergency-contacts` | Authenticated | የአደጋ ጊዜ ስልኮች |
| `GET/POST/PUT/DELETE` | `/api/admin/emergency-contacts` (`/{id}`) | `ADMIN` | የአደጋ ስልኮችን ማስተዳደር |
| `GET` | `/api/announcements` | Authenticated | ለተጠቃሚው ሚና active የሆኑ ማስታወቂያዎች |
| `GET/POST/PUT/DELETE` | `/api/admin/announcements` (`/{id}`) | `ADMIN` | የደህንነት ማስታወቂያዎችን ማስተዳደር |

### 7.6 Responder Operations, Admin Users, SLA Policies & Audit Logs
| Method | Path | Access | መግለጫ |
|---|---|---|---|
| `GET/POST` | `/api/devices` | `OFFICER`, `ADMIN` | የራስ responder devices መመዝገብ/ማየት |
| `POST` | `/api/devices/{deviceId}/heartbeat` | `OFFICER`, `ADMIN` | Device `lastSeenAt` ማዘመን |
| `DELETE` | `/api/devices/{deviceId}` | `OFFICER`, `ADMIN` | Device deactivate ማድረግ |
| `GET` | `/api/admin/devices` | `ADMIN` | ሁሉንም active responder devices ማየት |
| `GET` | `/api/shifts` | `OFFICER`, `ADMIN` | `OFFICER` የራሱን፣ `ADMIN` ሁሉንም shifts ያያል |
| `GET` | `/api/shifts/on-duty` | `OFFICER`, `ADMIN` | አሁን ሥራ ላይ ያሉ ኦፊሰሮች |
| `POST` | `/api/admin/shifts` | `ADMIN` | ለኦፊሰር shift መመደብ (overlap ይከለክላል) |
| `PATCH` | `/api/shifts/{shiftId}/status` | `OFFICER`, `ADMIN` | `ACTIVE` / `COMPLETED` / `CANCELLED` (Admin only cancel) |
| `GET/POST/PUT/DELETE` | `/api/admin/sla-policies` (`/{id}`) | `ADMIN` | SLA ፖሊሲዎችን ማስተዳደር |
| `GET` | `/api/admin/sla-policies/breaches` | `ADMIN` | SLA ያለፈባቸው ክፍት ሪፖርቶች |
| `GET` | `/api/admin/audit-logs` | `ADMIN` | የሲስተም audit trail (`action`, `entityType`, `entityId`, `page`, `size`) |
| `GET/POST/PUT/PATCH` | `/api/admin/users/**`, `/api/admin/officers` | `ADMIN` | ተጠቃሚ መፍጠር (`USER`/`OFFICER`/`ADMIN`), ማስተካከል, status መቀየር, password reset |

---

## 8. Configuration፣ ነባሪ Data (Seed) እና Tests

### 8.1 ዋና Environment Variables (`application.yaml`)
- `DB_URL` (`jdbc:postgresql://localhost:5432/incident_reporting_db`), `DB_USERNAME` (`postgres`), `DB_PASSWORD` (`kassa`)
- `SERVER_PORT` (`8081`)
- `UCSIRS_ALLOWED_EMAIL_DOMAINS` (`bdu.edu.et,bahrdar.edu.et`)
- `UCSIRS_ADMIN_EMAIL` (`admin@bahrdar.edu.et`), `UCSIRS_ADMIN_PASSWORD` (`Admin@12345`)
- `UCSIRS_UPLOAD_DIR` (`./uploads`), `UCSIRS_MAIL_ENABLED` (`false`)

### 8.2 `DataInitializer` ሲጀምር በራሱ የሚፈጥራቸው መዝገቦች (ባዶ ከሆኑ)
- **7 Default Incident Categories**
- **9 Default BiT Campus Locations** (`BIT-LIB`, `BIT-GATE`, `BIT-ACAD`, `BIT-LABS`, `BIT-ICT`, `BIT-DORM`, `BIT-CAFE`, `BIT-ADMIN`, `BIT-SPORT`)
- **4 Default Emergency Contacts**
- **4 Default SLA Policies** (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`)
- **1 Bootstrap Admin** (`admin@bahrdar.edu.et` — ሌላ `ADMIN` ከሌለ)

### 8.3 Scheduled SLA Monitor እና Isolated Test DB
- **Scheduled SLA Monitor (`SlaMonitorScheduler` + `@EnableScheduling`):** በየ `300000 ms` (5 ደቂቃ፣ `ucsirs.sla.monitor-interval-ms`) ክፍት ሪፖርቶችን ከ `SlaPolicy` ጋር አነጻጽሮ escalation ወይም resolution breach ሲደርስ ለ `ADMIN` እና ለተመደበ `OFFICER` አንድ ጊዜ ብቻ notification + `AuditLog` ይልካል።
- **Isolated Test DB (`PostgresTestContextInitializer`):** Docker ሲኖር (CI/CD) በራሱ Testcontainers `postgres:17-alpine` ይጠቀማል፤ Docker በሌለበት አካባቢ ደግሞ ከዋናው `incident_reporting_db` ተለይቶ ወደ `incident_reporting_test_db` ይገናኛል።

### 8.4 Tests ማስኬጃ
```powershell
.\mvnw clean test
```
- **ያለፉት Tests:** 35 unit & integration tests (`ExtendedEntitiesDomainTest`, `WorkflowPolicyTest`, `ImageStorageServiceTest`, `IncidentServiceTest`, `UserServiceTest`, `CsvUtilTest`, `EndToEndWorkflowTest`, `ExtendedFeaturesIntegrationTest`, `IncidentReportingSystemApplicationTests`, `AccessPolicyTest`, `LoginRateLimiterTest`, `SecurityAndExceptionHandlingTest`)።
