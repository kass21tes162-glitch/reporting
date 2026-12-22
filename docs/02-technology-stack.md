# Section B: Technology Stack

All technologies listed below are directly verified in [`pom.xml`](../pom.xml), [`application.yaml`](../src/main/resources/application.yaml), and [`src/main/resources/static/`](../src/main/resources/static/).

---

## 1. Backend Stack
| Technology | Version / Artifact | Purpose in UCSIRS |
| :--- | :--- | :--- |
| **Java** | Compiled with `--release 21` (tested on OpenJDK 27 runtime) | Core backend language using Java records for DTOs, enums, switch expressions, and `java.net.http.HttpClient` |
| **Spring Boot** | `3.4.5` (`spring-boot-starter-parent`) | Application runtime, embedded Apache Tomcat (`10.1.40` on port `8081`), auto-configuration, devtools |
| **Spring Web MVC** | `spring-boot-starter-web` (`6.2.6`) | REST API controllers, JSON serialization via Jackson, multipart photo uploads |
| **Spring Security** | `spring-boot-starter-security` (`6.4.5`) | Stateful HTTP session authentication (`JSESSIONID`), `@PreAuthorize` method security, BCrypt password encoding, Cookie CSRF (`XSRF-TOKEN`, raw SPA handler), logout invalidation |
| **Spring Security OAuth2 Client** | `spring-boot-starter-oauth2-client` | Optional Google OIDC Sign-In (`openid`, `profile`, `email`) enabled automatically when `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` are provided |
| **Spring Data JPA / Hibernate** | `spring-boot-starter-data-jpa` (`3.4.5` / Hibernate `6.6.13`) | ORM entities, Spring Data repositories, dynamic `Specification<T>` filtering, `@Version` optimistic locking |
| **Bean Validation (Jakarta)** | `spring-boot-starter-validation` | Request DTO validation (`@NotBlank`, `@Size`, `@Email`, custom `@ValidPhone`) |
| **Spring Mail** | `spring-boot-starter-mail` (`JavaMailSender`) | SMTP email dispatch alongside optional Brevo HTTP API and Webhook providers |
| **SpringDoc OpenAPI** | `springdoc-openapi-starter-webmvc-ui:2.8.6` | Auto-generated OpenAPI 3 documentation and Swagger UI (`/swagger-ui.html`, `/v3/api-docs`) |
| **Lombok** | `1.18.48` | Boilerplate reduction (`@Getter`, `@Setter`, `@AllArgsConstructor`, `@NoArgsConstructor`) |
| **Pure-JDK OOXML Writer** | Custom [`XlsxWorkbookWriter.java`](../src/main/java/com/bahrdar_university/incident_reporting_system/business/util/XlsxWorkbookWriter.java) | Zero-dependency `.xlsx` ZIP/XML workbook builder (`java.util.zip.ZipOutputStream`) for multi-sheet Excel exports (Apache POI is **not** used) |

---

## 2. Database & Migration Stack
| Technology | Version / Artifact | Purpose in UCSIRS |
| :--- | :--- | :--- |
| **PostgreSQL** | `org.postgresql:postgresql` (`42.7.5`), verified running against PostgreSQL 18.7 | Primary relational database storing all 20 application tables (`incident_reporting_db`) |
| **Flyway Core & PostgreSQL** | `flyway-core` + `flyway-database-postgresql` (`10.20.1`) | Versioned, repeatable SQL schema migrations (`V1__init.sql`, `V2__anonymous_incident_reporting.sql`, `V3__google_oauth2_login.sql`) with `baseline-on-migrate: true` |

> **Important Note on Database Engine:** MySQL / XAMPP is **not** implemented in this project. The datasource URL (`jdbc:postgresql://localhost:5432/incident_reporting_db`), Flyway SQL syntax (`BIGSERIAL`, `TIMESTAMP`, `DOUBLE PRECISION`, `BOOLEAN`), and Hibernate dialect target **PostgreSQL**.

---

## 3. Frontend Stack
| Technology | Implementation Details | Purpose in UCSIRS |
| :--- | :--- | :--- |
| **HTML5** | Static `.html` pages served from `src/main/resources/static/` | Multi-page application shells (Public, User, Officer, Admin portals); no Thymeleaf or server-side HTML templates |
| **CSS3** | Single unified stylesheet [`css/app.css`](../src/main/resources/static/css/app.css) + home page hero overrides | Dark operational app theme, light landing theme, solid `#000000` headers & footers, responsive grids & mobile table stacking |
| **Vanilla JavaScript (ES6 Modules)** | Modular scripts under [`static/js/`](../src/main/resources/static/js/) and `static/js/pages/` | Native `fetch` API wrapper (`api.js`), CSRF header injection, role-guarded app shell (`shell.js`), SVG chart rendering (`charts.js`), inline SVG icons (`icons.js`), HTML5 geolocation (`geo.js`), modals/toasts/validators (`ui.js`) |

> **Note:** No frontend build bundler (Webpack/Vite) or JS framework (React/Angular/Vue) or Bootstrap/Tailwind is used. All UI rendering runs natively in modern browsers with zero third-party JS/CSS CDN dependencies.

---

## 4. External Communication Providers
| Channel | Supported Providers | Default / Active Config |
| :--- | :--- | :--- |
| **Email** | `smtp`, `brevo`, `webhook`, `log` | Configured via `app.mail.*` / `.env` (`smtp` by default in `application.yaml`) |
| **SMS** | `afromessage`, `twilio`, `webhook`, `log` | Configured via `app.sms.*` / `.env` (`afromessage` via `.env`, defaulting to `log` if unset) |
| **External Map Deep Link** | Google Maps URLs (`https://www.google.com/maps?q=lat,lng`) | Opens reported coordinates directly in a new tab |

---

## 5. Testing Stack
| Technology | Purpose |
| :--- | :--- |
| **JUnit 5 (Jupiter)** | Unit testing of services, policies, validators, CSV/XLSX utilities |
| **Mockito (`5.x`)** | Repository, notification, and storage mocking in unit and controller slice tests |
| **Spring Boot Test / MockMvc (`@WebMvcTest`)** | HTTP security filter chain, CSRF, RBAC (`401`/`403`), rate limiting (`429`), and `GlobalExceptionHandler` testing |
| **AssertJ** | Fluent assertions on DTOs, `.xlsx` ZIP/XML contents, and error payloads |
| **Testcontainers / `@SpringBootTest`** | Optional full PostgreSQL workflow integration tests (when Docker or matching local PostgreSQL credentials are configured) |
