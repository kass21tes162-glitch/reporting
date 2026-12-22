# Section H: Installation and Deployment Guide

## 1. Required Software & Prerequisites
| Software | Version / Requirement | Notes |
| :--- | :--- | :--- |
| **Java Development Kit (JDK)** | JDK 21+ (verified with OpenJDK 27 at `C:\Users\chala\.jdks\openjdk-27`) | Project compiles with `<java.version>21</java.version>` |
| **Apache Maven** | Maven 3.9+ (or IntelliJ bundled Maven) | Dependencies cached in `%USERPROFILE%\.m2\repository` |
| **PostgreSQL Server** | PostgreSQL 15 – 18 (verified with PostgreSQL 18.7) | Must be running on `localhost:5432` |
| **IDE (Recommended)** | IntelliJ IDEA | Compiler configured with `-parameters` in [`pom.xml`](../pom.xml) & [`.idea/compiler.xml`](../.idea/compiler.xml) |
| **Web Browser** | Modern Chrome / Edge / Firefox | Required for ES6 modules, Fetch API, and Geolocation |

> **XAMPP / MySQL Clarification:** Although initial prompt templates sometimes reference XAMPP/MySQL, **this project runs strictly on PostgreSQL + Flyway** (`jdbc:postgresql://localhost:5432/incident_reporting_db`). You do **not** install MySQL or Apache/XAMPP to run UCSIRS—only PostgreSQL and Java are required.

---

## 2. Database Setup (PostgreSQL)
1. Install and start the PostgreSQL Windows service (`postgresql-x64-*`) on port `5432`.
2. Open **pgAdmin 4** or `psql` and create the database if it does not already exist:
   ```sql
   CREATE DATABASE incident_reporting_db;
   ```
3. You do **not** need to import tables manually. On startup, Flyway automatically executes:
   - `src/main/resources/db/migration/V1__init.sql` (creates all 20 tables)
   - `src/main/resources/db/migration/V2__anonymous_incident_reporting.sql` (adds anonymous reporting support)
   - `src/main/resources/db/migration/V3__google_oauth2_login.sql` (adds nullable `password_hash`, unique `google_subject`, and `auth_provider`)
4. On initial boot, [`DataInitializer.java`](../src/main/java/com/bahrdar_university/incident_reporting_system/business/config/DataInitializer.java) seeds:
   - 7 default incident categories
   - 9 BiT campus locations with GPS coordinates
   - Default emergency contacts (sample placeholder campus numbers)
   - 4 SLA policies
   - Initial Administrator account (if `ADMIN_PASSWORD` is configured or generated per startup log)

---

## 3. Configuration & Environment Variables (`.env` / `application.yaml`)
Key configuration properties in [`src/main/resources/application.yaml`](../src/main/resources/application.yaml):

```yaml
spring:
  config:
    import: optional:file:.env[.properties]
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5432/incident_reporting_db}
    username: ${DB_USERNAME:postgres}
    password: ${DB_PASSWORD:}

server:
  port: ${SERVER_PORT:8081}

ucsirs:
  oauth2:
    google:
      client-id: ${GOOGLE_CLIENT_ID:}
      client-secret: ${GOOGLE_CLIENT_SECRET:}
```

Copy [`.env.example`](../.env.example) to `.env` at the project root (or set OS/IntelliJ Run Configuration environment variables) — **never commit `.env` or real secrets to Git**:
- **Database:** `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- **App URL & Admin Bootstrap:** `UCSIRS_BASE_URL`, `UCSIRS_ADMIN_EMAIL`, `UCSIRS_ADMIN_NAME`, `UCSIRS_ADMIN_PASSWORD`
- **Google OAuth2 (optional):** `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`
- **Email (`ucsirs.mail.*`):** `UCSIRS_MAIL_ENABLED`, `UCSIRS_MAIL_PROVIDER` (`smtp` | `brevo` | `webhook`), `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `UCSIRS_MAIL_FROM`, `UCSIRS_MAIL_API_KEY`, `UCSIRS_MAIL_WEBHOOK_URL`
- **SMS (`ucsirs.sms.*`):** `UCSIRS_SMS_ENABLED`, `UCSIRS_SMS_PROVIDER` (`afromessage` | `twilio` | `webhook` | `log`), `UCSIRS_SMS_FROM`, `UCSIRS_SMS_COUNTRY_CODE`, `UCSIRS_SMS_ALERT_RECIPIENTS`, `UCSIRS_SMS_WEBHOOK_URL`, `UCSIRS_SMS_WEBHOOK_API_KEY`
- **Uploads:** `UCSIRS_UPLOAD_DIR` (defaults to `./uploads`)

### 3.1 Google Cloud Console Setup (for Google OAuth2 Sign-In)
Google Sign-In is **optional**; when `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` are unset, the server starts normally and redirects `/oauth2/authorization/google` to `/login.html?googleError=not_configured`.

To enable Google Sign-In:
1. Open [Google Cloud Console](https://console.cloud.google.com/) and select or create a project.
2. Go to **APIs & Services -> OAuth consent screen** (or **Google Auth Platform**):
   - Choose **External** (or **Internal** for Google Workspace only).
   - Fill in app name (e.g., `BiT UCSIRS`), user support email, and developer contact email.
   - Add scopes: `openid`, `email`, `profile`.
   - While in **Testing** mode, add your test Google email addresses under **Test users**.
3. Go to **APIs & Services -> Credentials -> Create Credentials -> OAuth client ID**:
   - Application type: **Web application**.
   - **Authorized JavaScript origins:** `http://localhost:8081` (plus your production HTTPS domain when deployed).
   - **Authorized redirect URIs:** `http://localhost:8081/login/oauth2/code/google` (plus `https://<your-domain>/login/oauth2/code/google` in production).
4. Copy the generated **Client ID** and **Client Secret** into your local `.env` file (never commit it):
   ```properties
   GOOGLE_CLIENT_ID=your-client-id.apps.googleusercontent.com
   GOOGLE_CLIENT_SECRET=your-client-secret
   ```
5. Restart the application. Spring Security automatically registers the Google OAuth2 client with scopes `openid`, `profile`, `email`.

---

## 4. IntelliJ IDEA Setup & Compiler Flag (`-parameters`)
Spring Boot `3.4.x` / Spring Web `6.2.x` requires parameter name metadata for request parameter binding when names aren't explicitly specified.
1. Open the repository root folder in IntelliJ IDEA as a Maven project.
2. Verify **Settings -> Build, Execution, Deployment -> Compiler -> Java Compiler -> Additional command line parameters** includes `-parameters` (already saved in `.idea/compiler.xml` and `maven-compiler-plugin` `<parameters>true</parameters>` in `pom.xml`).
3. If migrating or rebuilding after edits, run **Build -> Rebuild Project** so stale class files without `-parameters` are cleared.

---

## 5. Running the Application & Accessing Frontend
1. Run `IncidentReportingSystemApplication.main(...)` in IntelliJ IDEA, or via CLI:
   ```powershell
   mvn spring-boot:run
   ```
   *(If offline dependencies are already cached in `.m2`, pass `mvn -o spring-boot:run`.)*
2. Once Tomcat logs `Tomcat started on port 8081 (http)`:
   - **Public Portal:** `http://localhost:8081/`
   - **Anonymous Incident Reporting:** `http://localhost:8081/user/submit-incident.html`
   - **Sign In:** `http://localhost:8081/login.html`
   - **Swagger API UI:** `http://localhost:8081/swagger-ui.html` (authenticated)

---

## 6. Troubleshooting Common Errors

| Symptom / Error | Root Cause | Resolution |
| :--- | :--- | :--- |
| `Name for argument of type [boolean] not specified... Ensure '-parameters'` | Class files compiled in IntelliJ without `-parameters` | Rebuild project (`-parameters` is enabled in `.idea/compiler.xml` & `pom.xml`, and explicit `@PathVariable`/`@RequestParam` names are set in controllers) |
| `FATAL: password authentication failed for user "postgres"` | Mismatched `DB_PASSWORD` / `.env` vs local PostgreSQL password | Update `DB_PASSWORD` in `.env` or Run Configuration to match your local `postgres` password |
| `PKIX path building failed` on Windows external HTTPS (AfroMessage / Brevo) | Windows intermediate/root CA not in JVM `cacerts` | Resolved automatically via [`HttpClientSupport.java`](../src/main/java/com/bahrdar_university/incident_reporting_system/business/service/impl/HttpClientSupport.java) combining JVM `cacerts` + `Windows-ROOT` |
| AfroMessage returns `"+251... is unverified contact number"` | AfroMessage beta account restriction | Log in to your AfroMessage dashboard -> Contacts -> Verify the recipient number, then re-test via **Campus Ops & Audit -> Email & SMS Alerts -> Send Test SMS** |
| Offline Maven `Non-resolvable` / `Cannot reach central` | Network disabled or corporate firewall | Run Maven with `-o "-Daether.syncContext.named.factory=noop"` |
