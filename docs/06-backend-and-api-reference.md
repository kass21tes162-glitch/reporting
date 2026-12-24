# Section F: Backend Architecture & REST API Reference

## 1. Spring Boot Package Structure
Root package: `com.bahrdar_university.incident_reporting_system`

| Package / Directory | Contents & Responsibility |
| :--- | :--- |
| `IncidentReportingSystemApplication.java` | Main Spring Boot entry point (`@SpringBootApplication`, `@EnableScheduling`, `@EnableAsync`) |
| `security/` | `SecurityConfig`, `AuthController`, `AccessPolicy`, `ActiveAccountFilter`, `CurrentUser`, `JsonResponses`, `LoginRateLimiter`, `UserDetailsServiceImpl`, `UserPrincipal` |
| `business/config/` | `DataInitializer` (initial seed data), `OpenApiConfig` (Swagger/OpenAPI bean), `SlaMonitorScheduler` (periodic SLA breach scanner) |
| `business/controller/` | 12 domain REST controllers (`AdminExcelExportController`, `AdminUserController`, `AuditLogController`, `CampusLocationController`, `CategoryController`, `DashboardController`, `EmergencyContactController`, `IncidentCollaborationController`, `IncidentController`, `NotificationController`, `ProfileController`, `ResponderOpsController`) plus `AuthController` in `security/` |
| `business/service/interfaces/` | 14 service interfaces (`IAdminExcelExportService`, `IAuditLogService`, `ICampusLocationService`, `ICategoryService`, `IDashboardService`, `IEmailNotificationService`, `IEmergencyContactService`, `IImageStorageService`, `IIncidentCollaborationService`, `IIncidentService`, `INotificationService`, `IResponderDeviceService`, `IResponderShiftService`, `ISafetyAnnouncementService`, `ISlaPolicyService`, `ISmsNotificationService`, `IUserService` — 17 total) |
| `business/service/impl/` | Concrete `@Service` implementations, `HttpClientSupport` (combined JVM + Windows-ROOT TLS truststore), `NotificationDeliveryTracker`, `IncidentDeletionHelper` |
| `business/repository/` | 20 Spring Data JPA repositories + `IncidentSpecs`, `UserSpecs` |
| `business/entity/` & `enums/` | 20 JPA entities and 10 strongly-typed enums |
| `business/dto/` | Java `record` request/response DTOs and `PageResponse<T>` / `ErrorResponse` |
| `business/policy/` | `WorkflowPolicy` state-transition and triage rules |
| `business/mapper/` & `util/` & `validation/` | `IncidentMapper`, `CsvUtil`, `XlsxWorkbookWriter`, `ValidPhone`, `PhoneValidator` |
| `business/exception/` | `ApiException` and `@RestControllerAdvice` `GlobalExceptionHandler` |

---

## 2. Authentication & Session Model
- **Mechanism:** Form login (`POST /api/auth/login` with `application/x-www-form-urlencoded` `email` and `password`), creating an `HttpSession` (`JSESSIONID`, `HttpOnly`, `SameSite=Lax`).
- **CSRF Protection:** Double-submit cookie `XSRF-TOKEN` (`CookieCsrfTokenRepository.withHttpOnlyFalse()`). Clients send the cookie value in header `X-XSRF-TOKEN` on every state-changing `POST`, `PUT`, `PATCH`, `DELETE` request (fetched initially from `GET /api/auth/csrf`).
- **Account & Session Guard:** `ActiveAccountFilter` checks DB `accountStatus == ACTIVE` and compares `principal.sessionVersion` with `users.session_version` on every authenticated request.

---

## 3. Complete REST API Endpoint Reference

### 3.1 Authentication & Profile (`AuthController`, `ProfileController`)
| Method | Endpoint | Auth / Role | Purpose |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/auth/csrf` | Public | Issues `XSRF-TOKEN` cookie (`204 No Content`) |
| `POST` | `/api/auth/login` | Public + CSRF | Form login; `429` after 5 failed attempts |
| `POST` | `/api/auth/logout` | Authenticated + CSRF | Destroys session (`204`) |
| `GET` | `/api/auth/me` | Authenticated | Returns current user DTO (`401` if guest) |
| `POST` | `/api/auth/register` | Public + CSRF | Self-registers `USER` account (`201 Created`) |
| `POST` | `/api/auth/forgot-password` | Public + CSRF | Requests 6-digit SHA-256 reset code via email |
| `POST` | `/api/auth/reset-password` | Public + CSRF | Verifies code, updates password, invalidates sessions |
| `GET` | `/api/profile` | Authenticated | Load own profile |
| `PUT` | `/api/profile` | Authenticated + CSRF | Update `fullName` & `phone` (<=12 digits) |
| `PUT` | `/api/profile/password` | Authenticated + CSRF | Change password (verifies `currentPassword`) |

### 3.2 Incidents & Workflow (`IncidentController`)
| Method | Endpoint | Auth / Role | Purpose |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/incidents` | `USER` (`multipart/form-data`) | Submit authenticated report (+ optional `anonymous=true`, up to 3 images) |
| `POST` | `/api/incidents/anonymous` | Public (`multipart/form-data`) | Submit unauthenticated anonymous report (`reporter_id = NULL`, `is_anonymous = true`) |
| `GET` | `/api/incidents` | `USER`, `OFFICER`, `ADMIN` | Role-scoped filtered search (`q`, `status`, `priority`, `categoryId`, `officerId`, `from`, `to`, `unassigned`, `sort`, `page`, `size`) |
| `GET` | `/api/incidents/{id}` | Role + `AccessPolicy` | Detailed incident view (updates, assignments, images, permitted actions) |
| `GET` | `/api/incidents/{id}/images/{imageId}` | Role + `AccessPolicy` | Streams verified image bytes inline (`X-Content-Type-Options: nosniff`) |
| `POST` | `/api/incidents/{id}/status` | `OFFICER`, `ADMIN` (`WorkflowPolicy`) | Change incident status (with optional/mandatory note) |
| `POST` | `/api/incidents/{id}/reopen` | **`ADMIN`** | Reopen a `CLOSED` incident back to `UNDER_REVIEW` (mandatory `reason`) |
| `POST` | `/api/incidents/{id}/assign` | **`ADMIN`** | Assign or reassign an active `OFFICER` |
| `PUT` | `/api/incidents/{id}/priority` | **`ADMIN`** | Set priority (`LOW`, `MEDIUM`, `HIGH`, `CRITICAL`); `HIGH`/`CRITICAL` notifies SMS+Email |
| `PUT` | `/api/incidents/{id}/category` | **`ADMIN`** | Re-categorize incident |
| `POST` | `/api/incidents/{id}/updates` | `OFFICER`, `ADMIN` | Add internal or reporter-visible note |
| `GET` | `/api/admin/incidents/export` | **`ADMIN`** | Export filtered incidents CSV & stamp `exported_at` |
| `DELETE` | `/api/admin/incidents/{id}` | **`ADMIN`** | Delete single incident (guarded by `exported_at != null`) |
| `DELETE` | `/api/admin/incidents/exported` | **`ADMIN`** | Bulk delete matching previously exported incidents |

#### Example: Reopen Closed Report Request & Response
```http
POST /api/incidents/b2b9d4c1-2f00-4a1d-9a4e-8c9a5e70f211/reopen HTTP/1.1
Content-Type: application/json
X-XSRF-TOKEN: <token>

{
  "reason": "New CCTV footage and witness statement require re-examination.",
  "visibleToReporter": true
}
```
Response (`200 OK`): Returns updated `Detail` DTO with `status: "UNDER_REVIEW"`, `closedAt: null`, preserved historical `updates` plus the newly appended reopen update & note, and `actions.canAssign: true`.

### 3.3 Admin Excel (`.xlsx`) Export (`AdminExcelExportController`)
| Method | Endpoint | Auth / Role | Purpose |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/admin/export/excel` | **`ADMIN`** | Generates and downloads 13-sheet `.xlsx` workbook (`application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`), honoring optional `Filter` query params for incidents |

### 3.4 Collaboration & Investigation (`IncidentCollaborationController`)
- `GET/POST /api/incidents/{incidentId}/comments`, `PUT/DELETE /api/incidents/{incidentId}/comments/{commentId}`
- `GET/POST /api/incidents/{incidentId}/evidence` (`OFFICER`, `ADMIN`), `POST .../evidence/{evidenceId}/verify` (`ADMIN`)
- `GET/POST /api/incidents/{incidentId}/escalations` (`OFFICER`, `ADMIN`), `POST .../escalations/{escalationId}/acknowledge` (`ADMIN`)
- `GET /api/incidents/{incidentId}/feedback`, `POST /api/incidents/{incidentId}/feedback` (`USER` on own resolved/closed non-anonymous incident)
- `GET/POST /api/incidents/{incidentId}/witnesses`, `PUT /api/incidents/{incidentId}/witnesses/{witnessId}` (`OFFICER`, `ADMIN`)

### 3.5 Announcements, Emergency Contacts, Campus Locations, Shifts, SLA, Notifications & Users
- **Dashboard:** `GET /api/dashboard` (role-tailored KPIs + chart counts)
- **Categories:** `GET /api/categories` (public), `GET/POST /api/admin/categories`, `PUT/DELETE /api/admin/categories/{id}`
- **Campus Locations:** `GET /api/campus-locations` (public), `GET /api/campus-locations/nearest?lat=..&lng=..` (public), `GET/POST/PUT/DELETE /api/admin/campus-locations`
- **Emergency Contacts:** `GET /api/emergency-contacts` (public, active only), `GET/POST /api/admin/emergency-contacts`, `PUT/DELETE /api/admin/emergency-contacts/{id}`
- **Safety Announcements:** `GET /api/announcements` (public returns active unexpired where `targetRole = null`; authenticated returns matching role), `GET/POST /api/admin/announcements`, `PUT/DELETE /api/admin/announcements/{id}`
- **Shifts & Devices (`ResponderOpsController`):** `GET/POST /api/devices`, `POST /api/devices/{deviceId}/heartbeat`, `DELETE /api/devices/{deviceId}`, `GET /api/admin/devices`, `GET /api/shifts`, `GET /api/shifts/on-duty`, `POST /api/admin/shifts`, `PATCH /api/shifts/{shiftId}/status`, `GET/POST/PUT/DELETE /api/admin/sla-policies`, `GET /api/admin/sla-policies/breaches`, `GET /api/incidents/{incidentId}/sla`
- **Users (`AdminUserController`):** `GET /api/admin/users`, `GET/PUT /api/admin/users/{id}`, `POST /api/admin/users`, `PATCH /api/admin/users/{id}/status`, `PUT /api/admin/users/{id}/password`, `POST /api/admin/users/{id}/password-reset-email`, `GET /api/admin/officers`
- **Notifications (`NotificationController`):** `GET /api/notifications`, `GET /api/notifications/unread-count`, `POST /api/notifications/{id}/read`, `POST /api/notifications/read-all`, `DELETE /api/notifications/{id}`, `DELETE /api/notifications`, `GET /api/admin/notifications/channels`, `POST /api/admin/notifications/test-sms`
- **Audit Logs (`AuditLogController`):** `GET /api/admin/audit-logs` (`ADMIN`)
