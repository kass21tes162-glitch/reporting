# Section E: Database Documentation

## 1. Database Engine & Schema Strategy
- **RDBMS:** PostgreSQL (verified against PostgreSQL 18.7; compatible with PostgreSQL 15+)
- **Database Name:** `incident_reporting_db`
- **Migration Tool:** Flyway (`flyway-core` + `flyway-database-postgresql`)
- **Migration Scripts:**
  1. [`V1__init.sql`](../src/main/resources/db/migration/V1__init.sql) — Creates all 20 tables and indexes.
  2. [`V2__anonymous_incident_reporting.sql`](../src/main/resources/db/migration/V2__anonymous_incident_reporting.sql) — Drops `NOT NULL` on `incidents.reporter_id` and `incident_updates.updated_by`, and adds `incidents.is_anonymous BOOLEAN NOT NULL DEFAULT FALSE`.
  3. [`V3__google_oauth2_login.sql`](../src/main/resources/db/migration/V3__google_oauth2_login.sql) — Drops `NOT NULL` on `users.password_hash`, adds nullable `users.google_subject VARCHAR(255)` with unique index `uk_users_google_subject`, and adds `users.auth_provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL'`.
- **JPA Setting:** `spring.jpa.hibernate.ddl-auto=validate` ensures Hibernate verifies entity mappings match the Flyway schema on startup.

---

## 2. Entity Relationship Diagram (ERD)

```mermaid
erDiagram
    users ||--o{ incidents : "reports (nullable if anonymous)"
    users ||--o{ incidents : "assigned_officer_id"
    incident_categories ||--o{ incidents : "categorizes"
    incidents ||--o{ incident_images : "attaches"
    incidents ||--o{ incident_assignments : "tracks"
    incidents ||--o{ incident_updates : "timeline"
    incidents ||--o{ notifications : "triggers"
    incidents ||--o{ incident_comments : "discusses"
    incidents ||--o{ evidence_notes : "documents"
    incidents ||--o{ incident_escalations : "escalates"
    incidents ||--o| incident_feedback : "evaluates (1-to-1)"
    incidents ||--o{ incident_witnesses : "records"

    users ||--o{ incident_assignments : "officer / assigned_by"
    users ||--o{ incident_updates : "updated_by (nullable)"
    users ||--o{ notifications : "recipient"
    users ||--o{ audit_logs : "actor"
    users ||--o{ responder_devices : "owns"
    users ||--o{ responder_shifts : "officer / created_by"
    users ||--o{ safety_announcements : "published_by"
    users ||--o{ password_reset_tokens : "resets"

    campus_locations ||--o{ responder_shifts : "patrol zone"
    campus_locations ||--o{ safety_announcements : "target zone"
    incident_categories ||--o{ sla_policies : "optional scope"
```

---

## 3. Complete Table Reference (20 Tables)

### 3.1 `users`
Stores all registered accounts (`USER`, `OFFICER`, `ADMIN`).
| Column | Type / Constraints | Description |
| :--- | :--- | :--- |
| `user_id` | `BIGSERIAL PRIMARY KEY` | Internal surrogate primary key |
| `public_id` | `UUID NOT NULL UNIQUE` | External API identifier |
| `full_name` | `VARCHAR(100) NOT NULL` | Display name |
| `email` | `VARCHAR(150) NOT NULL UNIQUE` | Login username (lowercase) |
| `password_hash` | `VARCHAR(100)` (nullable per V3) | BCrypt password hash (`NULL` for Google-only accounts; never exported) |
| `google_subject` | `VARCHAR(255) UNIQUE` | Immutable Google OIDC `sub` identifier (nullable; indexed by `uk_users_google_subject`) |
| `auth_provider` | `VARCHAR(20) NOT NULL DEFAULT 'LOCAL'` | Account creation provider (`LOCAL` or `GOOGLE`) |
| `role` | `VARCHAR(20) NOT NULL CHECK (USER/OFFICER/ADMIN)` | System access role |
| `job` | `VARCHAR(20) NOT NULL CHECK (STUDENT/LECTURER/OTHER)` | Campus affiliation |
| `account_status` | `VARCHAR(20) NOT NULL` | `ACTIVE` or `INACTIVE` |
| `phone` | `VARCHAR(30)` | Validated contact phone (max 12 digits) |
| `session_version` | `BIGINT` | Incremented on password change/reset to invalidate active sessions |
| `created_at`, `updated_at` | `TIMESTAMP NOT NULL` | Audit timestamps |

### 3.2 `incident_categories`
| Column | Type / Constraints | Description |
| :--- | :--- | :--- |
| `category_id` | `BIGSERIAL PRIMARY KEY` | Category primary key |
| `name` | `VARCHAR(100) NOT NULL UNIQUE` | Unique category title |
| `description` | `VARCHAR(255)` | Category scope description |
| `is_active` | `BOOLEAN NOT NULL` | Controls visibility on report form |
| `created_at` | `TIMESTAMP NOT NULL` | Creation timestamp |

### 3.3 `incidents`
Core incident entity storing report details, workflow state, and triage metadata.
| Column | Type / Constraints | Description |
| :--- | :--- | :--- |
| `incident_id` | `BIGSERIAL PRIMARY KEY` | Numeric ID (formatted externally as `INC-000001`) |
| `public_id` | `UUID NOT NULL UNIQUE` | External API UUID |
| `reporter_id` | `BIGINT REFERENCES users(user_id)` | Nullable (`NULL` for anonymous submissions per V2) |
| `category_id` | `BIGINT NOT NULL REFERENCES incident_categories(category_id)` | Incident type |
| `location` | `VARCHAR(200) NOT NULL` | Campus building/zone text |
| `latitude`, `longitude` | `DOUBLE PRECISION` | Optional GPS coordinates |
| `incident_datetime` | `TIMESTAMP NOT NULL` | When the incident occurred |
| `description` | `VARCHAR(5000) NOT NULL` | Narrative report description |
| `priority` | `VARCHAR(20) NOT NULL` | `LOW`, `MEDIUM`, `HIGH`, `CRITICAL` |
| `status` | `VARCHAR(20) NOT NULL` | `SUBMITTED`, `UNDER_REVIEW`, `ASSIGNED`, `IN_PROGRESS`, `RESOLVED`, `CLOSED` |
| `assigned_officer_id` | `BIGINT REFERENCES users(user_id)` | Currently assigned security officer |
| `is_anonymous` | `BOOLEAN NOT NULL DEFAULT FALSE` | Added in V2; hides reporter identity everywhere |
| `exported_at` | `TIMESTAMP` | Timestamp of last CSV/Excel export (enables Admin delete guard) |
| `sla_escalation_notified_at`, `sla_breach_notified_at` | `TIMESTAMP` | SLA alert deduplication timestamps |
| `created_at`, `updated_at` | `TIMESTAMP NOT NULL` | Lifecycle timestamps |
| `closed_at` | `TIMESTAMP` | Set upon closure; reset to `NULL` if Admin reopens report |
| `version` | `BIGINT NOT NULL` | Optimistic locking `@Version` column |

### 3.4 `incident_images`
| Column | Type / Constraints | Description |
| :--- | :--- | :--- |
| `image_id` | `BIGSERIAL PRIMARY KEY` | Primary key |
| `public_id` | `UUID NOT NULL UNIQUE` | Public image UUID |
| `incident_id` | `BIGINT NOT NULL REFERENCES incidents(incident_id)` | Parent incident |
| `stored_file_name` | `VARCHAR(100) NOT NULL UNIQUE` | UUID filename on disk |
| `original_file_name` | `VARCHAR(150) NOT NULL` | Sanitized client filename |
| `content_type` | `VARCHAR(50) NOT NULL` | `image/jpeg` or `image/png` |
| `size_bytes` | `BIGINT NOT NULL` | File size |
| `uploaded_at` | `TIMESTAMP NOT NULL` | Upload timestamp |

### 3.5 `incident_assignments`
Immutable audit history of every officer assignment or reassignment.
- `assignment_id` (`PK`), `incident_id` (`FK -> incidents`), `officer_id` (`FK -> users`), `assigned_by` (`FK -> users`), `note` (`VARCHAR(500)`), `assigned_at` (`TIMESTAMP`).

### 3.6 `incident_updates`
Immutable chronological timeline of submissions, status changes (including reopens), priority/category changes, assignments, and notes.
- `update_id` (`PK`), `incident_id` (`FK -> incidents`), `updated_by` (`FK -> users`, nullable per V2 for anonymous submissions), `update_type` (`SUBMISSION`, `STATUS_CHANGE`, `ASSIGNMENT`, `PRIORITY_CHANGE`, `CATEGORY_CHANGE`, `NOTE`), `status` (`IncidentStatus` at time of update), `update_note` (`VARCHAR(2100)`), `is_public` (`BOOLEAN`), `created_at` (`TIMESTAMP`).

### 3.7 `notifications`
- `notification_id` (`PK`), `public_id` (`UUID`), `user_id` (`FK -> users`), `incident_id` (`FK -> incidents`, nullable), `message` (`VARCHAR(500)`), `is_read` (`BOOLEAN`), `created_at` (`TIMESTAMP`).

### 3.8 `audit_logs`
System-wide immutable security & operational audit trail (indexes on `created_at DESC` and `(entity_type, entity_id)`).
- `audit_id` (`PK`), `public_id` (`UUID`), `actor_id` (`FK -> users`, nullable), `actor_email`, `actor_role`, `action`, `entity_type`, `entity_id`, `details` (`VARCHAR(1000)`), `ip_address` (`VARCHAR(45)`), `created_at`.

### 3.9 `campus_locations`
Pre-seeded BiT campus zones with coordinates.
- `location_id` (`PK`), `public_id` (`UUID`), `code` (`UNIQUE`), `name` (`UNIQUE`), `building_or_zone`, `description`, `latitude`, `longitude`, `is_active`, `created_at`, `updated_at`.

### 3.10 `emergency_contacts`
Public & admin-managed campus emergency contact directory.
- `contact_id` (`PK`), `public_id` (`UUID`), `name`, `department`, `phone` (validated <=12 digits), `alternate_phone`, `email`, `available_hours`, `priority_order`, `is_active`, `created_at`, `updated_at`.

### 3.11 `evidence_notes`
Chain-of-custody investigation notes (`DIGITAL_PHOTO`, `CCTV_FOOTAGE`, `PHYSICAL_ITEM`, `DOCUMENT`, `OTHER`) with admin verification.
- `evidence_id` (`PK`), `public_id` (`UUID`), `incident_id` (`FK`), `recorded_by` (`FK`), `title`, `evidence_type`, `note`, `storage_reference`, `verified`, `verified_by` (`FK`), `verified_at`, `created_at`.

### 3.12 `incident_comments`
Threaded comments supporting `is_internal = true` (staff-only) or public reporter discussion.
- `comment_id` (`PK`), `public_id` (`UUID`), `incident_id` (`FK`), `author_id` (`FK`), `body`, `is_internal`, `is_edited`, `created_at`, `updated_at`.

### 3.13 `incident_escalations`
Priority escalation log from Officers/Admins with Admin acknowledgment.
- `escalation_id` (`PK`), `public_id` (`UUID`), `incident_id` (`FK`), `escalated_by` (`FK`), `escalated_to` (`FK`), `previous_priority`, `new_priority`, `reason`, `acknowledged`, `acknowledged_by` (`FK`), `acknowledged_at`, `created_at`.

### 3.14 `incident_feedback`
One-to-one post-resolution rating (`incident_id` `UNIQUE`) submitted by non-anonymous reporters on `RESOLVED`/`CLOSED` incidents.
- `feedback_id` (`PK`), `public_id` (`UUID`), `incident_id` (`UNIQUE FK`), `submitted_by` (`FK`), `rating`, `response_speed_rating`, `comment`, `created_at`, `updated_at`.

### 3.15 `incident_witnesses`
Witness contact & statement registry attached to an incident (`phone` validated <=12 digits).
- `witness_id` (`PK`), `public_id` (`UUID`), `incident_id` (`FK`), `added_by` (`FK`), `full_name`, `phone`, `email`, `affiliation`, `statement`, `contacted`, `created_at`, `updated_at`.

### 3.16 `responder_devices`
- `device_id` (`PK`), `public_id` (`UUID`), `user_id` (`FK`), `device_name`, `platform` (`ANDROID`/`IOS`/`WEB`/`RADIO`), `device_token` (`UNIQUE`, excluded from `.xlsx`), `is_active`, `last_seen_at`, `created_at`, `updated_at`.

### 3.17 `responder_shifts`
- `shift_id` (`PK`), `public_id` (`UUID`), `officer_id` (`FK -> users`), `campus_location_id` (`FK -> campus_locations`), `shift_start`, `shift_end`, `status` (`SCHEDULED`, `ACTIVE`, `COMPLETED`, `CANCELLED`), `notes`, `created_by` (`FK`), `created_at`, `updated_at`.

### 3.18 `safety_announcements`
- `announcement_id` (`PK`), `public_id` (`UUID`), `title`, `message` (`VARCHAR(3000)`), `severity` (`INFO`, `WARNING`, `URGENT`), `target_role` (nullable -> public when `NULL`), `campus_location_id` (`FK`, nullable), `published_by` (`FK -> users`), `is_active`, `expires_at`, `created_at`, `updated_at`.

### 3.19 `sla_policies`
- `policy_id` (`PK`), `public_id` (`UUID`), `name` (`UNIQUE`), `priority`, `category_id` (`FK`, nullable), `response_target_minutes`, `resolution_target_minutes`, `escalation_minutes`, `is_active`, `created_at`, `updated_at`.

### 3.20 `password_reset_tokens`
- `token_id` (`PK`), `public_id` (`UUID`), `user_id` (`FK -> users ON DELETE CASCADE`), `token_hash` (SHA-256 hex, 64 chars), `expires_at`, `used_at`, `attempts`, `requested_by_admin`, `created_at`.

---

## 4. Key Relationship Explanations
1. **Incident <-> Reporter & Officer:** An `incidents` row has two independent foreign keys to `users`: `reporter_id` (nullable to support anonymous reporting without a user account) and `assigned_officer_id` (set when an Admin assigns an officer).
2. **Incident <-> Status History & Assignments:** Every status change—including `RESOLVED -> CLOSED`, `RESOLVED -> IN_PROGRESS`, and **Admin reopening `CLOSED -> UNDER_REVIEW`**—inserts a new immutable row into `incident_updates` and `audit_logs` without altering prior rows, preserving the complete chronological audit record.
3. **Emergency Contacts & Campus Locations:** `emergency_contacts.department` stores the responsible unit name, while `campus_locations` provides coordinate-mapped BiT zones referenced by `safety_announcements` and `responder_shifts`.
