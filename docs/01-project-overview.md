# Section A: Project Overview

## 1. Introduction
The **University Campus Safety and Incident Reporting System (BiT UCSIRS)** is a full-stack web application designed exclusively for **Bahir Dar Institute of Technology (BiT)**, Bahir Dar University. It provides students, academic staff, support personnel, campus visitors, security officers, and safety administrators with a centralized, auditable digital platform for reporting campus safety incidents, coordinating emergency response, tracking investigation lifecycles, publishing safety advisories, and maintaining emergency contact directories.

---

## 2. Problem Statement
Traditional paper logbooks, ad-hoc phone calls, and informal messaging groups create critical operational gaps in campus safety management:
- **Delayed visibility:** Incidents in laboratories, dormitories, gates, or outdoor grounds often reach security desks without structured location details, GPS coordinates, or photographic evidence.
- **No structured tracking:** Reporters lack a transparent audit trail of whether a report is being reviewed, assigned, investigated, or closed.
- **Barriers to reporting:** Witnesses or victims hesitant to share their identity had no anonymous submission mechanism.
- **Fragmented communications & reporting:** Urgent alerts were difficult to dispatch reliably over Email/SMS, and administrators lacked structured multi-sheet Excel (`.xlsx`) exports or immutable reopenable status workflows.

---

## 3. Project Objectives
1. Provide a **24/7 digital intake channel** supporting both **authenticated users** and **anonymous campus visitors**.
2. Enforce a deterministic **incident lifecycle workflow** (`SUBMITTED -> UNDER_REVIEW -> ASSIGNED -> IN_PROGRESS -> RESOLVED -> CLOSED`) with **admin-controlled reopening** (`CLOSED -> UNDER_REVIEW`) that preserves complete audit history.
3. Improve situational awareness using **campus location zones**, **HTML5 geolocation & Google Maps links**, and verified **JPG/PNG evidence uploads** (magic-byte validated).
4. Equip security officers with **duty shift check-ins**, **responder device heartbeats**, **investigation comments**, **evidence notes**, **witness logs**, and **SLA tracking**.
5. Empower administrators with **real-time dashboards**, **complete multi-worksheet `.xlsx` system exports**, **user/category/campus-zone management**, **emergency contact & safety announcement publishing**, and **multi-channel Email/SMS alerting**.

---

## 4. Scope of the System
**In Scope:**
- Public landing portal (`index.html`) featuring campus gallery, safety announcements, clickable emergency contacts, sign-in, and anonymous reporting.
- Self-registration (`register.html`) and OTP/link-based password recovery (`forgot-password.html`).
- Anonymous and authenticated incident submission (`/user/submit-incident.html`), geolocation parsing, and up to 3 image attachments.
- Role-tailored dashboards and workflows for **Students/Staff (`USER`)**, **Security Officers (`OFFICER`)**, and **Administrators (`ADMIN`)**.
- SLA breach monitoring (`SlaMonitorScheduler`), collaboration sub-modules (comments, evidence notes, escalations, witnesses, reporter feedback), immutable audit logs, Email notifications (SMTP / Brevo / Webhook), SMS notifications (AfroMessage / Twilio / Webhook / Log), CSV export, and 13-sheet Excel `.xlsx` system export.

**Out of Scope (Honest Boundaries):**
- Real-time automated emergency dispatch to municipal external services (911/police CAD integration).
- Native mobile iOS/Android applications (only web UI + responder device token registry exist).
- Dedicated standalone database tables for academic "Departments" or runtime GUI "System Settings" (department labels live inside `emergency_contacts.department`; system settings live in `application.yaml` / `.env`).

---

## 5. Main Features
- **Dual Reporting Modes:** Authenticated student/staff reporting with personal tracking + completely unauthenticated anonymous reporting (`is_anonymous = true`, `reporter_id = NULL`).
- **12-Digit Phone Enforcement:** Strict client-side input filtering and server-side `@ValidPhone` / `PhoneValidator` enforcement across profiles, registration, user admin, emergency contacts, and witnesses.
- **Controlled Incident Reopening:** Authorized administrators can reopen `CLOSED` reports back to `UNDER_REVIEW` with a mandatory reason and confirmation prompt while keeping every prior timeline update intact.
- **Public Safety Hub & Home Sections:** Unauthenticated access to active public announcements (`URGENT` highlighted with detail modal) and clickable `tel:` emergency contacts, alongside full Admin CRUD management.
- **Complete Excel (`.xlsx`) Export:** Pure-JDK OOXML `.xlsx` generator (`XlsxWorkbookWriter` + `AdminExcelExportService`) exporting 13 organized worksheets with formula-injection neutralization and strict exclusion of password hashes, reset tokens, device tokens, and API secrets.
- **Email & SMS Alerting:** Multi-provider delivery with TLS truststore hardening (`HttpClientSupport`) for Windows environments and sanitized delivery logs.

---

## 6. Target Users
| User Group | Role Code | Typical Actors at BiT |
| :--- | :--- | :--- |
| **Anonymous Visitor** | Unauthenticated (`permitAll` subset) | Campus guests, witnesses wishing to remain anonymous, external visitors reading emergency contacts or public announcements |
| **Reporter** | `USER` | Undergraduate/Postgraduate/PhD students (`STUDENT`), Lecturers (`LECTURER`), and non-teaching campus staff (`OTHER`) |
| **Security Officer** | `OFFICER` | BiT campus patrol guards, duty supervisors, and safety response officers |
| **Administrator** | `ADMIN` | BiT Campus Safety Directorate administrators and system operators |

---

## 7. System Architecture

```mermaid
flowchart TB
    subgraph Client["Client Layer (Browser / Mobile Web)"]
        UI["Static HTML5 + CSS3 + Modular ES6 JS\n(/index.html, /user/*, /officer/*, /admin/*)"]
    end

    subgraph WebSecurity["Spring Security & Web Layer (Port 8081)"]
        Sec["SecurityConfig\n(Session Auth, RBAC, Cookie CSRF,\nActiveAccountFilter, LoginRateLimiter)"]
        Ctrl["REST Controllers (13 Classes)\n/api/** JSON & Multipart Endpoints\nOpenAPI / Swagger UI (/swagger-ui.html)"]
        Err["GlobalExceptionHandler\nUniform ErrorResponse JSON"]
    end

    subgraph Business["Business Service & Policy Layer"]
        Svc["Service Implementations\n(IncidentService, AdminExcelExportService,\nUserService, NotificationService, Ops Services)"]
        Pol["Policies & Validators\nWorkflowPolicy | AccessPolicy | PhoneValidator"]
        Xlsx["XlsxWorkbookWriter (OOXML .xlsx)\n& ImageStorageService (Magic Bytes)"]
        Sched["SlaMonitorScheduler\n(Scheduled SLA Breach Detection)"]
    end

    subgraph Data["Persistence & External Integrations"]
        Repo["Spring Data JPA Repositories (20)\n& Specifications"]
        DB[("PostgreSQL Database\n(20 Tables via Flyway V1 + V2)")]
        FS[("Local Filesystem Storage\n(./uploads/incidents/)")]
        Mail["Email Providers\n(SMTP / Brevo / Webhook)"]
        SMS["SMS Providers\n(AfroMessage / Twilio / Webhook / Log)"]
    end

    UI -->|"HTTPS/HTTP Fetch + X-XSRF-TOKEN"| Sec
    Sec --> Ctrl
    Ctrl --> Err
    Ctrl --> Svc
    Svc --> Pol
    Svc --> Xlsx
    Sched --> Svc
    Svc --> Repo
    Repo --> DB
    Xlsx --> FS
    Svc --> Mail
    Svc --> SMS
```
