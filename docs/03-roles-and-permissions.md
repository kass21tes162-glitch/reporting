# Section C: User Roles and Permissions

UCSIRS enforces a **two-layer authorization model**:
1. **Endpoint-Level Security:** [`SecurityConfig.java`](../src/main/java/com/bahrdar_university/incident_reporting_system/security/SecurityConfig.java) (URL matchers) + `@PreAuthorize(...)` method annotations.
2. **Object-Level & Workflow Security:** [`AccessPolicy.java`](../src/main/java/com/bahrdar_university/incident_reporting_system/security/AccessPolicy.java) and [`WorkflowPolicy.java`](../src/main/java/com/bahrdar_university/incident_reporting_system/business/policy/WorkflowPolicy.java) in the service layer (returning `404 Not Found` for hidden incidents to prevent ID enumeration).

---

## 1. Role Definitions

| Role Code | Display Label | Account Required? | Target Users |
| :--- | :--- | :---: | :--- |
| **Visitor (Public)** | Anonymous Visitor | No | Anyone accessing public landing page, registration, password reset, emergency contacts, public announcements, or anonymous incident reporting |
| **`USER`** | Reporter / User | Yes (`ACTIVE`) | BiT Students (`STUDENT`), Lecturers (`LECTURER`), and Other Campus Staff (`OTHER`) |
| **`OFFICER`** | Security Officer | Yes (`ACTIVE`, created by Admin) | Campus security patrol officers and safety responders |
| **`ADMIN`** | Administrator | Yes (`ACTIVE`) | Campus Safety Directorate administrators managing triage, users, configurations, and system exports |

---

## 2. Capability & Permission Matrix

| Capability / Resource | Anonymous Visitor | `USER` (Reporter) | `OFFICER` (Responder) | `ADMIN` (Administrator) |
| :--- | :---: | :---: | :---: | :---: |
| View public Home Page, Emergency Contacts, Public Announcements | **Yes** | **Yes** | **Yes** | **Yes** |
| View role-targeted Safety Announcements | Public only (`targetRole = null`) | Public + `USER` | Public + `OFFICER` | Public + `ADMIN` |
| Self-register (`USER` account) & Reset forgotten password | **Yes** | N/A | N/A | N/A |
| Submit **Anonymous** Incident Report (`POST /api/incidents/anonymous`) | **Yes** | **Yes** (if submitting without session/using anonymous mode) | No (anonymous UI allows when public; signed-in `OFFICER`/`ADMIN` redirected to dashboard) | N/A |
| Submit **Authenticated** Incident Report (`POST /api/incidents`) | No (`401`) | **Yes** (`anonymous` optional flag) | No (`403`) | No (`403`) |
| View own submitted reports (`reporter_id = self` & `!anonymous`) | No | **Yes** | No | N/A (sees all) |
| View incidents assigned to self (`assigned_officer_id = self`) | No | No (`404`) | **Yes** | N/A (sees all) |
| View **all** incidents (including anonymous reports, with reporter identity nullified for anonymous) | No | No | No | **Yes** |
| View internal comments, assignment history, SLA breaches | No | No (hidden) | **Yes** (on assigned incidents) | **Yes** |
| Post public comments on visible incident | No | **Yes** (own open/resolved reports) | **Yes** (assigned) | **Yes** |
| Post internal comments, log evidence notes, add/update witnesses, escalate incident | No | No | **Yes** (assigned) | **Yes** |
| Verify evidence notes / Acknowledge escalations | No | No | No (`403`) | **Yes** |
| Submit post-resolution feedback rating (`RESOLVED`/`CLOSED` reports) | No | **Yes** (own non-anonymous reports) | No (`403`) | No (`403`) |
| Change incident status (`SUBMITTED -> UNDER_REVIEW`, `RESOLVED -> CLOSED / IN_PROGRESS`) | No | No (`403`) | No | **Yes** |
| Change incident status (`ASSIGNED -> IN_PROGRESS`, `IN_PROGRESS -> RESOLVED`) | No | No (`403`) | **Yes** (on assigned incident) | No |
| **Reopen CLOSED report** (`CLOSED -> UNDER_REVIEW`) with mandatory reason | No | No (`403`) | No (`403`) | **Yes** |
| Assign / reassign officer, change Priority or Category | No | No (`403`) | No (`403`) | **Yes** |
| Export Filtered CSV / Delete exported incidents | No | No (`403`) | No (`403`) | **Yes** |
| **Export Complete Multi-Sheet Excel (`.xlsx`)** | No | No (`403`) | No (`403`) | **Yes** |
| Manage Users, Officers, Categories, Campus Locations, Contacts, Announcements, SLA Policies, Shifts, Audit Logs, Test SMS | No | No (`403`) | No (`403`) | **Yes** |
| Manage own responder devices & check-in/complete own shifts | No | No (`403`) | **Yes** (own) | **Yes** |
| View & manage own notifications & own profile/password | No | **Yes** | **Yes** | **Yes** |

---

## 3. Incident Lifecycle & Role Transitions (`WorkflowPolicy`)

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED: Created by USER or Anonymous Visitor
    SUBMITTED --> UNDER_REVIEW: ADMIN starts review
    UNDER_REVIEW --> ASSIGNED: ADMIN assigns Officer
    ASSIGNED --> IN_PROGRESS: OFFICER starts work
    IN_PROGRESS --> RESOLVED: OFFICER completes work (Note required)
    RESOLVED --> CLOSED: ADMIN closes incident
    RESOLVED --> IN_PROGRESS: ADMIN sends back for rework (Note required)
    CLOSED --> UNDER_REVIEW: ADMIN reopens report (Reason required, history preserved)
```

### Key Workflow Rules
- **Anonymous Privacy Rule:** When `incident.isAnonymous() == true`, `reporter_id` is stored as `NULL` in PostgreSQL (`V2` migration). Even Administrators and Officers receive `reporter = null` in API DTOs and `"Anonymous"` in Excel/CSV exports. Moreover, `AccessPolicy.canViewIncident` blocks any user account from querying an anonymous incident even if stale references existed.
- **Reopen Integrity Rule:** Reopening a `CLOSED` incident via `POST /api/incidents/{id}/reopen` (or `POST /api/incidents/{id}/status` with `UNDER_REVIEW`):
  1. Verifies caller is `ADMIN`.
  2. Requires a non-blank `reason` / `note` (1–2000 characters).
  3. Clears `closedAt` back to `null`.
  4. Never deletes or modifies previous `incident_updates` or `audit_logs`; instead appends a `STATUS_CHANGE` entry (`Report reopened from Closed to Under Review.`), a `NOTE` entry containing the reason, and an `INCIDENT_REOPENED` audit log entry.
  5. Enables assignment/reassignment (`WorkflowPolicy.canAssign(UNDER_REVIEW) == true`) and triage editing again.
