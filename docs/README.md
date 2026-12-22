# UCSIRS – Complete Technical Documentation

**System:** University Campus Safety and Incident Reporting System (BiT UCSIRS)  
**Institution:** Bahir Dar Institute of Technology (BiT), Bahir Dar University  
**Backend:** Java (JDK 21 target / Spring Boot 3.4.5)  
**Database:** PostgreSQL with Flyway Schema Migrations (`V1__init.sql`, `V2__anonymous_incident_reporting.sql`, `V3__google_oauth2_login.sql`)  
**Frontend:** Static HTML5, CSS3, and Modular Vanilla JavaScript (ES Modules)

---

## Documentation Index

| Document | Section | Description |
| :--- | :---: | :--- |
| [01-project-overview.md](01-project-overview.md) | **A** | Introduction, problem statement, objectives, scope, main features, target users, and system architecture |
| [02-technology-stack.md](02-technology-stack.md) | **B** | Verified backend, database, frontend, security, and external notification technologies |
| [03-roles-and-permissions.md](03-roles-and-permissions.md) | **C** | Detailed permissions and workflow authority for Administrator, Security Officer, Student/Staff (`USER`), and Anonymous Visitor |
| [04-page-by-page-guide.md](04-page-by-page-guide.md) | **D** | Page-by-page technical reference for every implemented Public, User, Officer, and Admin page |
| [05-database-documentation.md](05-database-documentation.md) | **E** | Complete PostgreSQL schema documentation (all 20 tables), keys, relationships, and Entity Relationship Diagram |
| [06-backend-and-api-reference.md](06-backend-and-api-reference.md) | **F** | Package structure, controllers, services, repositories, DTOs, and REST API endpoints with examples |
| [07-security-documentation.md](07-security-documentation.md) | **G** | Authentication, RBAC, object-level access control, CSRF, rate limiting, validation, privacy, and audit logging |
| [08-installation-and-deployment.md](08-installation-and-deployment.md) | **H** | Step-by-step setup for JDK, IntelliJ IDEA, PostgreSQL, environment variables, startup, and troubleshooting |
| [09-testing-documentation.md](09-testing-documentation.md) | **I** | Automated test suites, security verification, Excel export tests, notification tests, and QA checklist |
| [10-user-manuals.md](10-user-manuals.md) | **J** | Role-based step-by-step operational guides for Visitors, Students, Officers, and Administrators |

> **Database Engine Note:** The existing codebase uses **PostgreSQL** (`org.postgresql:postgresql` + Flyway migrations under `src/main/resources/db/migration/`) rather than MySQL/XAMPP. In accordance with engineering accuracy standards, all database and deployment instructions document the actual PostgreSQL implementation.
