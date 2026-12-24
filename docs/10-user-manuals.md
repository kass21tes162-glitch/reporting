# Section J: User Manuals

---

## 1. Anonymous Visitor User Guide
Visitors can view safety information and submit incident reports **without logging in or creating an account**.

### A. Viewing Campus Safety Announcements & Emergency Contacts
1. Open the BiT UCSIRS home page (`http://localhost:8081/`).
2. Click **Announcements** in the black navigation bar (or scroll down to **Campus Safety Announcements**).
   - Urgent notices appear highlighted with a red **Urgent Emergency** badge.
   - Click **View details** on any card to read the complete notice, zone, publisher, and validity timestamp.
3. Click **Emergency Contacts** (or scroll to the **Emergency Contacts** section).
   - Locate the required service unit (e.g., Campus Security Control Desk, Health Clinic, Fire Safety).
   - Tap or click **Call now** (`tel:` link) to initiate a phone call directly from a mobile phone or connected calling app.

### B. Submitting an Incident Report Anonymously
1. From the Home Page header or hero banner, click **Anonymous Report** (or **Submit Anonymous Report** in the Emergency Contacts section).
2. You are taken directly to `/user/submit-incident.html` with **Anonymous Submission Mode** active (black header/footer, no account required).
3. Complete the required fields:
   - **Category:** Select the matching incident category.
   - **Location:** Choose a quick BiT campus area preset or type the specific building/room/block.
   - **GPS Coordinates (Optional):** Click **Detect my GPS location** or paste a Google Maps URL/coordinates.
   - **Date & Time:** Select when the incident happened.
   - **Urgent:** Check the urgent box if immediate campus response is needed.
   - **Description:** Provide a clear description (minimum 10 characters).
   - **Supporting Photos (Optional):** Attach up to 3 JPG or PNG photos (max 5 MB each).
4. Click **Submit anonymously**.
5. Save the displayed **Reference ID** (e.g., `INC-000105`). No name, email, or account link is stored on anonymous reports.

---

## 2. Student / Lecturer / Campus Staff (`USER`) Manual
### A. Registration & Sign-In
1. Click **Sign in** -> **Create account** (`/register.html`) to register as a **Student**, **Lecturer**, or **Other Staff**.
2. Enter your email, optional phone number (**maximum 12 digits**), and password (5–72 chars with uppercase, lowercase, and a digit).
3. Sign in at `/login.html` to reach your **User Dashboard** (`/user/dashboard.html`).

### B. Submitting & Tracking Reports
1. Click **Submit Incident** in the sidebar.
2. Fill in the form. Optionally check **Submit this report anonymously** if you want your signed-in identity hidden from staff and administrators.
3. Open **My Reports** (`/user/my-reports.html`) to search/filter your named submissions, and click any Reference ID to view:
   - Live 6-stage status stepper (`Submitted` -> `Closed`)
   - Progress updates timeline and supporting photos
   - Comment thread to reply to staff
   - **Feedback Rating** form once your report reaches **Resolved** or **Closed**
4. Manage your name, 12-digit phone, and password under **My Profile** (`/profile.html`), and check alerts in **Notifications** (`/notifications.html`).

---

## 3. Security Officer (`OFFICER`) Manual
*Note: Officer accounts are created by an Administrator.*

### A. Reviewing Assigned Incidents
1. Sign in at `/login.html` to open the **Officer Dashboard** (`/officer/dashboard.html`), showing assigned workload and priority charts.
2. Go to **Assigned Incidents** (`/officer/assigned-incidents.html`) to filter incidents by status or priority.

### B. Investigating & Updating Status
1. Click an assigned Reference ID to open **Incident Details** (`/officer/incident-details.html`).
2. When beginning field investigation, click **Start work** to transition `Assigned -> In Progress`.
3. Use the collaboration panels to:
   - Post **Progress Updates / Internal Notes** (uncheck *Show to reporter* for staff-only notes).
   - Add **Threaded Comments** (public or internal).
   - Log **Chain-of-Custody Evidence Notes** (`DIGITAL_PHOTO`, `CCTV_FOOTAGE`, `PHYSICAL_ITEM`, etc.).
   - Record **Witness Statements** (12-digit phone validated).
   - Submit an **Escalation** request if priority must be raised.
4. Once resolved, click **Mark completed for review**, enter a **mandatory summary resolution note**, and confirm in the dialog (`In Progress -> Resolved`).

### C. Managing Duty Shifts & Responder Devices
1. Open **Shifts & Devices** (`/officer/shifts.html`).
2. Click **Check in** on a `Scheduled` shift (`Scheduled -> Active`) and **Complete** when finished.
3. Register mobile/radio devices and click **Ping** to update device heartbeat status.

---

## 4. Administrator (`ADMIN`) Manual
### A. Reviewing, Triaging, Assigning & Reopening Incidents
1. Open **Incident Management** (`/admin/incidents.html`) or click a recent incident from **Admin Dashboard** (`/admin/dashboard.html`).
2. On **Incident Details**:
   - Click **Start review** (`Submitted -> Under Review`).
   - Adjust **Priority** (`Low`, `Medium`, `High`, `Critical` — High/Critical triggers Email + Urgent SMS alerts) and **Category**.
   - Select an active officer in **Assign Officer** and submit (`Under Review -> Assigned`).
   - When an officer marks a report **Resolved**, either click **Close incident** (with confirmation -> `Closed`) or **Send back for rework** (requires note + confirmation -> `In Progress`).
3. **Reopening a Closed Report:**
   - Open any `Closed` incident report.
   - Under **Workflow**, click **Reopen report**.
   - Enter the **mandatory Reason for reopening** (choose whether the note is visible to the reporter), submit, and confirm in the confirmation modal.
   - The report returns to **Under Review** (`closedAt` cleared), preserves the entire prior timeline & closure history, logs an `INCIDENT_REOPENED` audit entry, and can now be assigned/worked through the normal lifecycle again.

### B. Exporting Complete System Excel (`.xlsx`)
1. From **Admin Dashboard**, click **Export Excel (.xlsx)** to download the full multi-worksheet workbook covering Summary, Incidents, Users, Students, Officers, Admins, Categories, Departments & Contacts, Assignments, Incident History, Announcements, Shifts & SLA Policies, and Audit Logs.
2. From **Incident Management**, apply search/status/priority/date filters first, then click **Export Excel (.xlsx)** to export matching incidents alongside all system sheets (never exposing passwords, hashes, or API tokens).

### C. Managing Emergency Contacts, Announcements, Users & SMS Alerts
1. **Campus Ops & Audit -> Announcements (`/admin/operations.html`):** Create notices with severity (`Info`, `Warning`, `Urgent Emergency`), audience (`Public & All Roles` appears on the public Home Page), zone, and optional expiration; use **Publish / Unpublish**, **Edit**, and **Delete** (with confirmation).
2. **Campus Ops & Audit -> Emergency Contacts:** Add contacts (12-digit phone enforcement), **Edit**, **Activate / Deactivate**, and **Delete** (with confirmation).
3. **User Management (`/admin/users.html`) & Incident Categories (`/admin/categories.html`):** Manage accounts, roles, passwords, password reset emails, and active categories.
4. **Campus Ops & Audit -> Email & SMS Alerts:** Inspect provider status and send a live **Test SMS** to verify gateway connectivity.
