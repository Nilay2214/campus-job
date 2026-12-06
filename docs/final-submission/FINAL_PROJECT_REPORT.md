# CampusJobs — Smart Campus Placement Portal
# Final-Year Engineering Project Report

**Author / Project Owner:** Nilay Bhamare  
**Repository:** `Nilay2214/campus-job`  
**Live Frontend:** https://campus-job-amber.vercel.app  
**Live Backend:** https://campus-job-veqq.onrender.com  

---

## Table of Contents

1. Abstract
2. Introduction
3. Problem Statement
4. Objectives
5. Scope & Limitations
6. System Requirements (Functional & Non-Functional)
7. Technology Stack & Architectural Justification
8. Literature & Industry Context Survey
9. High-Level System Architecture
10. Module-Wise Detailed Design
11. Database Design & Entity-Relationship Schema
12. Data Flow Diagrams (DFD)
13. Key Sequence Workflows
14. Security Architecture & Defense-in-Depth
15. Concurrency & Distributed Reliability Engineering
16. Mobile OTP & Indian `+91` DLT Compliance Architecture
17. REST API Specification Summary
18. Frontend Architecture & UI/UX Engineering
19. DevOps, Cloud Deployment & Environment Configuration
20. Testing Strategy & Verified Results
21. Production Incidents & Engineering Case Studies
22. Comparison of Indian `+91` SMS Providers
23. Challenges Faced & Engineering Resolutions
24. Author Ownership & Engineering Contributions
25. Future Enhancements Roadmap
26. Conclusion
27. References

---

## 1. Abstract

Campus placement cells at engineering colleges frequently coordinate hundreds of final-year students, external recruiters, job announcements, resume submissions, and selection shortlists using disconnected spreadsheets, ad-hoc email threads, and static Google Forms. Such fragmented workflows introduce data inconsistency, unauthorized file exposure, duplicate submissions, weak auditability, and lack of real-time applicant tracking.

**CampusJobs** is a full-stack, cloud-deployed Campus Placement Management Portal built with **Java 17 / Spring Boot 3.2.5**, **React 18 / Vite / Tailwind CSS**, **TiDB Cloud Serverless (MySQL 8 dialect)**, **Firebase Authentication**, and **Brevo TLS SMTP**. The system implements three role-isolated portals—**Student**, **Recruiter**, and **Administrator**—backed by stateless JWT authentication, Spring Security method-level RBAC (`@PreAuthorize`), ownership-checked PDF resume management, and interactive Recharts placement analytics.

Beyond standard CRUD placement workflows, CampusJobs incorporates production-grade distributed engineering patterns: TiDB `REPEATABLE READ` concurrency stabilization (`StudentProfileInitializer` current-read locking), mandatory Indian `+91` mobile onboarding (`OnboardingInterceptor`) separating unverified claims (`pending_phone_number`) from verified identities (`phone_number`), purpose-isolated (`LOGIN` vs `LINK_PHONE`) HMAC-SHA256 OTP tokens, cross-instance DB pessimistic phone locks (`phone_otp_locks`), atomic UTC-day SMS quota accounting (`sms_daily_usage`), and an AES-256-GCM encrypted transactional SMS outbox (`sms_outbox_messages`) executing external provider calls strictly outside database transactions. Verification across **332 automated Maven backend tests**, **3 frontend utility unit tests**, Vite production bundling, and live Render/Vercel cloud deployments confirms full functional and security readiness.

---

## 2. Introduction

Institutional placement management requires precise coordination among three stakeholder groups with distinct privileges and trust boundaries:
- **Students** seek a unified dashboard to build structured academic profiles, maintain validated PDF resumes, search filtered opportunities, submit one-click applications, and monitor hiring outcomes (`PENDING`, `SHORTLISTED`, `SELECTED`, `REJECTED`).
- **Recruiters** require dedicated company profile authoring, job lifecycle controls (`ACTIVE`, `CLOSED`, `DRAFT`), server-side paginated candidate filtering, isolated access strictly to resumes of candidates who applied to their jobs, and single-click pipeline transitions.
- **Placement Administrators (TPO Cell)** need executive platform metrics, user account governance (enable/disable without role mutation), company overviews, visual placement trend charts, formula-safe CSV exports, and platform audit logs.

CampusJobs solves these requirements in a cohesive monorepo (`backend/` + `frontend/` + `docs/`) engineered for zero-secret configuration hygiene, horizontal stateless deployment on Render and Vercel, and resilient distributed database behavior on TiDB Serverless.

---

## 3. Problem Statement

Traditional campus recruitment suffers from five core technical and operational deficiencies:
1. **Unstructured Coordination & Manual Tracking:** Spreadsheet-driven placement tracking fails to enforce deadlines, job status checks, or uniqueness constraints, leading to duplicate applications and stale shortlist communications.
2. **Broken Access Control & Resume Leaks (IDOR Risk):** Publicly shared drive links or predictable static upload paths (`/uploads/<name>.pdf`) expose student PII and resumes to unauthorized parties.
3. **Database Race Conditions in Serverless Environments:** Parallel dashboard fetches on distributed SQL engines (such as TiDB under `REPEATABLE READ` snapshot isolation) can collide during lazy profile initialization, causing duplicate-key failures (`SQL Error 1062`).
4. **Insecure Account Verification & Unbounded OTP Cost Risks:** Naive mobile OTP flows store plain hashes, allow pre-claiming phone numbers during signup, confuse login vs account-linking tokens, or execute slow external SMS HTTP calls inside database locks while exposing platforms to unbounded SMS billing.
5. **Weak Configuration & Validation Hygiene:** Hardcoded credentials, disabled startup verification, and lack of automated test coverage prevent safe continuous cloud delivery.

---

## 4. Objectives

- Design and deploy a **role-isolated placement management platform** separating Student, Recruiter, and Admin capabilities cleanly at both router and backend API boundaries.
- Enforce **strict multi-factor-ready authentication** combining email verification (Brevo SMTP), Firebase Google OAuth2 sign-in, password reset token versioning, and mandatory Indian `+91` contact capture with non-spoofable pending vs verified phone separation.
- Protect all stored resumes via **`%PDF-` magic-byte inspection**, UUID disk storage, `/uploads/**` HTTP denial, and ownership-verified streaming (`ResumeAccessService`).
- Eliminate concurrency defects under **TiDB Serverless** using isolated `REQUIRES_NEW` transactions and `PESSIMISTIC_WRITE` current reads (`StudentProfileInitializer`).
- Architect a **production-hardened SMS OTP pipeline** featuring HMAC-SHA256 OTP hashing, cross-instance DB locking (`phone_otp_locks`), persistent UTC daily quota (`sms_daily_usage`), and an AES-256-GCM encrypted outbox (`sms_outbox_messages`) that safely fails closed when paid SMS is disabled.
- Deliver complete automated test suites (`332` backend + `3` frontend unit tests) and cloud-verified deployment across **Vercel** and **Render**.

---

## 5. Scope & Limitations

### Scope Included
- Complete Student, Recruiter, and Admin web portals built in React 18 + Tailwind CSS.
- Stateless Spring Boot REST API with email/password registration, email verification tokens, forgot/reset password, Google Firebase OAuth onboarding, mobile phone linking (`LINK_PHONE`), and OTP architecture (`LOGIN`).
- Durable file upload/download for PDF resumes with magic-byte validation (`<= 5 MB`).
- Admin analytics charts (Recharts), CSV placement exports, and derived audit trail inspection.
- Containerized builds (`backend/Dockerfile`, `docker-compose.yml`, `docker-compose.prod.yml`) and cloud hosting configs (`vercel.json`).

### Intentional Scope Boundaries & Limitations
- **Paid Live SMS Dispatch Intentionally Disabled:** In adherence to zero-cost academic safety, paid Twilio SMS credentials and `OTP_HASH_SECRET` are not activated in production; SMS dispatch fails closed cleanly (`HTTP 503`) until TRAI DLT registration and Render secrets are manually supplied (documented in `docs/final-submission/INDIAN_SMS_DLT_AND_ACTIVATION_GUIDE.md`).
- **Schema Migration Strategy:** Hibernate `ddl-auto=update` handles additive table evolution in current environments; upgrading to versioned SQL migrations (`Flyway`/`Liquibase`) + `validate` is documented for enterprise hardening.
- **Resume Storage Medium:** Resumes persist on Render Persistent Disk (`/var/data/uploads/resumes`) behind `FileStorageService`, designed for drop-in replacement with Amazon S3 or Cloudflare R2 if horizontal multi-region disk sharing is needed later.

---

## 6. System Requirements (Functional & Non-Functional)

### 6.1 Functional Requirements
- **FR1 — Registration & Role Governance:** Support self-registration for `STUDENT` and `RECRUITER` roles with mandatory valid `+91` mobile number and password confirmation; reject `ADMIN` self-registration (`400`/`403`).
- **FR2 — Email Verification & Welcome Lifecycle:** Generate single-use SHA-256 tokens valid for 24 hours; activate `User.enabled=true` on verification; trigger post-commit welcome emails asynchronously via Brevo SMTP.
- **FR3 — Google OAuth & Mandatory Phone Onboarding:** Authenticate Firebase ID tokens; gate first-time users lacking mobile contact capture via `/onboarding/mobile` and server-side `OnboardingInterceptor` (`403 PHONE_ONBOARDING_REQUIRED`), while preserving legacy users.
- **FR4 — Authenticated Phone Linking:** Allow Students and Recruiters to inspect phone verification status (`PENDING`/`VERIFIED`) and link/verify a unique mobile number via purpose-isolated `LINK_PHONE` OTP without overwriting account roles.
- **FR5 — Student Profile, Resume & Applications:** Manage academic details (`department`, `branch`, `cgpa`, `skills`, `graduationYear`), upload/delete PDF resumes, search/filter jobs, apply once per job prior to deadline, and withdraw `PENDING` applications.
- **FR6 — Recruiter Job & Pipeline Management:** CRUD owned company profiles and job postings (`ACTIVE`, `CLOSED`, `DRAFT`), review paginated applicants, inspect candidate details/resumes only for owned jobs, and update hiring statuses (`PENDING`, `SHORTLISTED`, `SELECTED`, `REJECTED`).
- **FR7 — Admin Governance & Analytics:** View platform KPIs, search and enable/disable users without altering roles, inspect company job counts, explore Recharts placement trends, download sanitized CSV reports, and view audit logs.

### 6.2 Non-Functional Requirements
- **Security:** Stateless JWT bearer authentication, BCrypt password hashing, HMAC-SHA256 OTP digests, AES-256-GCM outbox encryption, CSP/HSTS/Frame-Deny/NoSniff headers, XSS URL sanitization, and strict CORS allowlists.
- **Reliability & Concurrency:** Zero HikariCP connection pinning during external HTTP calls; safe handling of TiDB snapshot isolation (`REPEATABLE READ`) and concurrent duplicate inserts (`1062` elimination).
- **Performance:** Server-side JPA Specifications (`JobSpecification`) and Spring Data `Pageable` sorting/filtering across large job/application datasets; async non-blocking mail thread pool (`mailTaskExecutor`).
- **Maintainability & Portability:** Layered MVC architecture (`controller` -> `service` -> `repository` -> `entity`), OpenAPI/Swagger documentation (`springdoc`), Docker multi-stage build, and zero secrets committed to VCS.

---

## 7. Technology Stack & Architectural Justification

| Layer | Technology / Library | Version / Spec | Engineering Justification |
|---|---|---|---|
| **Backend Runtime** | Java & Spring Boot | Java 17, Boot 3.2.5 | LTS JVM type safety, mature Spring Security 6, actuator health probes, transaction templates |
| **Security & Auth** | Spring Security, JJWT, Firebase | JJWT 0.12.5, BCrypt | Stateless JWT validation, `@PreAuthorize` RBAC, HMAC-SHA256 / AES-256-GCM JCA primitives |
| **ORM & Database** | Spring Data JPA, Hibernate, MySQL/TiDB | MySQL 8.0 / TiDB Cloud | ACID transactions, pessimistic row locks (`PESSIMISTIC_WRITE`), JPA Specifications |
| **Frontend UI** | React, Vite, Tailwind CSS, Recharts | React 18, Vite 5.4 | Fast ESM bundling, route code-splitting, accessible responsive SaaS components |
| **HTTP & Routing** | Axios, React Router v6, React Toastify | SPA Rewrite (`vercel.json`) | Global JWT header injection, `401`/`403` onboarding interceptor, clean role guards |
| **Email & Identity** | Spring Mail (`JavaMailSender`), Brevo SMTP, Firebase Web SDK | TLS Port 587 | Real transactional delivery decoupled via `@TransactionalEventListener(AFTER_COMMIT)` |
| **Testing & QA** | JUnit 5, Mockito, MockMvc, H2, Node Test Runner | Maven Surefire 3.1.2 | Fast deterministic H2-MySQL-mode integration verification (`332` backend + `3` FE tests) |
| **Cloud Hosting** | Render (Docker) & Vercel (Edge) | Continuous CD via `main` | Automatic TLS, persistent volume mount (`/var/data/uploads`), separate static CDN caching |

---

## 8. Literature & Industry Context Survey

Modern recruitment systems face distinct architectural challenges compared with general CRUD web apps:
1. **Transactional Outbox Pattern (Microservices & Enterprise Systems):** Coupling an external third-party HTTP request (SMS or email gateway) inside a database transaction violates resource-isolation principles. Storing an outbox record inside the local commit and dispatching HTTP I/O afterward prevents database lock starvation and connection-pool exhaustion under network spikes.
2. **Distributed Consensus & TiDB Snapshot Isolation:** Distributed NewSQL databases like TiDB use Multi-Version Concurrency Control (MVCC) with `REPEATABLE READ` by default. Unlike naive assumptions about single-node lock visibility, reading without `FOR UPDATE` after acquiring a parent lock can still observe a stale snapshot—requiring explicit current reads (`LockModeType.PESSIMISTIC_WRITE`).
3. **NIST SP 800-63B & TRAI DLT Messaging Standards:** Enterprise OTP pipelines require short expiration windows, limited retry attempts, secret-keyed HMAC digests (mitigating offline brute-force against 6-digit spaces), purpose separation, and Indian TRAI DLT header/template governance for `+91` SMS delivery.

---

## 9. High-Level System Architecture

CampusJobs follows a clean decoupled **three-tier cloud topology** (visualized in [`SYSTEM_DIAGRAMS.md`](SYSTEM_DIAGRAMS.md)):
1. **Presentation Tier (Vercel Edge CDN):** Serves the React 18 SPA bundle (`frontend/dist`), enforces browser CSP/Frame headers via `vercel.json`, hosts Firebase Google OAuth popup flow, and communicates over HTTPS JSON APIs via `src/api/api.js`.
2. **Application & Security Tier (Render Container — Spring Boot):** Runs embedded Tomcat (`:8080`) with `SecurityFilterChain`, `JwtAuthenticationFilter`, `OnboardingInterceptor`, REST controllers, service transaction boundaries, `OtpDispatchCoordinator`, and `FileStorageService` backed by a Render Persistent Disk.
3. **Data & External Integration Tier:** Connects over SSL JDBC (`HikariCP`) to **TiDB Cloud Serverless** (UTC mode), over TLS SMTP to **Brevo** for async verification/welcome/reset emails, over HTTPS to Firebase public keys/auth metadata, and (when explicitly enabled) to Twilio Programmable Messaging via out-of-transaction dispatch.

---

## 10. Module-Wise Detailed Design

### 10.1 Identity, Onboarding & Security Module
- **`AuthController` & `AuthService`:** Orchestrates registration, email verification, password reset (`tokenVersion` invalidation), Firebase OAuth user provisioning, mandatory phone onboarding (`/api/auth/onboarding/mobile`), phone status queries, `LINK_PHONE` OTP linking, and `LOGIN` OTP verification.
- **`OnboardingInterceptor` & `WebMvcConfig`:** Intercepts `/api/students/**`, `/api/recruiters/**`, `/api/applications/**` when `AppUserDetails.isPhoneOnboardingRequired()` is true, returning `HTTP 403` with `code: PHONE_ONBOARDING_REQUIRED`.
- **`EnvConfigValidator`:** Enforces fail-fast startup validation under `@Profile("prod")` for `JWT_SECRET`, database SSL config, `FIREBASE_PROJECT_ID`, HTTPS CORS origins, positive SMS daily quota, and SMS cryptographic secrets (`OTP_HASH_SECRET`) if Twilio is configured.

### 10.2 Student Portal & Concurrency-Safe Profile Module
- **`StudentProfileController` & `StudentService`:** Manages academic profiles and PDF uploads.
- **`StudentProfileInitializer`:** Eliminates duplicate-key races (`SQL Error 1062`) during concurrent login/dashboard loads by executing in `Propagation.REQUIRES_NEW`, locking the parent `users` row (`findByIdForUpdate`), and performing a locking current read (`findByUserIdForUpdate`) before inserting an initial profile row.
- **`JobService` & `JobSpecification`:** Builds dynamic parameterized SQL criteria for title, location, salary bounds, skills, company, employment type, work mode, and active deadline filtering.
- **`ApplicationService`:** Enforces active job status, deadline checks, duplicate prevention (`existsByStudentIdAndJobId` + DB unique constraint), and `PENDING`-only withdrawal.

### 10.3 Resume Storage & Access Control Module
- **`FileStorageService`:** Validates `<= 5 MB` limit, enforces `application/pdf` + `%PDF-` binary magic bytes, writes randomized UUID `.pdf` filenames under `uploads.resume-dir`, and checks canonical path prefixes.
- **`ResumeAccessController` & `ResumeAccessService`:** Blocks direct HTTP `/uploads/**` (`denyAll()`) and serves resumes strictly through `GET /api/resumes/student/{studentId}` after verifying `ADMIN`, owning `STUDENT`, or a `RECRUITER` owning a job applied to by that student.

### 10.4 Recruiter & Company Portal Module
- **`CompanyController` & `CompanyService`:** Recruiter-scoped CRUD for employer entities (`findByIdAndRecruiter`).
- **`RecruiterJobController` & `RecruiterService`:** Ownership-checked create, read, update (`PUT`), and delete (`DELETE`) for job postings.
- **`RecruiterApplicationController`, `RecruiterCandidateController` & `RecruiterApplicationService`:** Paginated applicant review, candidate cross-job application inspection, and validated pipeline state updates (`PENDING`, `SHORTLISTED`, `SELECTED`, `REJECTED`).

### 10.5 Admin Governance & Analytics Module
- **`AdminController` & `AdminService`:** Aggregated KPI counters (`AdminDashboardStatsDTO`), searchable user list, account activation/deactivation (`PATCH /api/admin/users/{id}/status` without touching `role`), company directory with job counts, monthly/status/work-mode analytics (`AdminAnalyticsDTO`), top-performer reports (`AdminReportDTO`), and derived audit logs (`AdminAuditLogDTO`).

### 10.6 Mobile OTP & Encrypted Outbox Module
- **`OtpDispatchCoordinator`:** Two/three short `REQUIRES_NEW` transactions surrounding out-of-transaction dispatch. Serializes per-phone requests via `phone_otp_locks` (`SELECT ... FOR UPDATE`), enforces cooldown/hourly/resend policies, reserves UTC quota (`sms_daily_usage`), stores HMAC-SHA256 `MobileOtpToken` + AES-256-GCM `SmsOutboxMessage`, releases locks, calls `SmsService`, and reconciles `SENT`, `AMBIGUOUS`, or `FAILED`.
- **`TokenCleanupService`:** Scheduled background task purging stale expired/used verification tokens and outbox entries older than retention bounds (`retentionHours >= 2`).

---

## 11. Database Design & Entity-Relationship Schema

CampusJobs models **11 JPA entities** mapped to MySQL 8 / TiDB tables (`docs/er-diagram.txt` & `SYSTEM_DIAGRAMS.md`):

1. **`users` (`User`):** `id` (PK), `email` (unique), `password`, `full_name`, `phone_number` (unique nullable verified identity), `pending_phone_number` (unverified registration/onboarding claim), `phone_verified`, `onboarding_completed` (`Boolean` tri-state), `auth_provider`, `role` (`STUDENT`/`RECRUITER`/`ADMIN`), `enabled`, `token_version`, `created_at`.
2. **`student_profiles` (`StudentProfile`):** `id` (PK), `user_id` (unique FK -> `users.id`), `full_name`, `phone`, `department`, `branch`, `cgpa`, `graduation_year`, `skills`, `bio`, `linkedin_url`, `github_url`, `portfolio_url`, `resume_url`.
3. **`companies` (`Company`):** `id` (PK), `name`, `industry`, `website`, `location`, `description`, `logo`, `recruiter_user_id` (FK -> `users.id`), `created_at`, `updated_at`.
4. **`jobs` (`Job`):** `id` (PK), `title`, `description`, `eligibility`, `required_skills`, `location`, `salary_min`, `salary_max`, `employment_type`, `work_mode`, `experience`, `deadline`, `status`, `company_id` (FK -> `companies.id`), `recruiter_user_id` (FK -> `users.id`), `created_at`, `updated_at`.
5. **`applications` (`Application`):** `id` (PK), `student_id` (FK -> `student_profiles.id`), `job_id` (FK -> `jobs.id`), unique constraint `uk_application_student_job (student_id, job_id)`, `status`, `applied_at`.
6. **`email_verification_tokens` (`EmailVerificationToken`):** `id` (PK), `token_hash` (unique SHA-256 hex, 64), `user_id` (FK), `expiry`, `used`, `created_at`.
7. **`password_reset_tokens` (`PasswordResetToken`):** `id` (PK), `token_hash` (unique SHA-256 hex, 64), `user_id` (FK), `expiry`, `used`, `created_at`.
8. **`mobile_otp_tokens` (`MobileOtpToken`):** `id` (PK), `phone_number`, `user_id`, `purpose` (`LOGIN`/`LINK_PHONE`), `otp_hash` (HMAC-SHA256 hex, 64), `expiry`, `attempts`, `resend_count`, `used`, `created_at`.
9. **`phone_otp_locks` (`PhoneOtpLock`):** `phone_number` (PK VARCHAR(24)) — dedicated lock-anchor row for multi-instance serialization.
10. **`sms_daily_usage` (`SmsDailyUsage`):** `usage_date` (UTC `LocalDate` PK), `sent_count` (int) — atomic daily spend ceiling.
11. **`sms_outbox_messages` (`SmsOutboxMessage`):** `id` (PK), `phone_number`, `encrypted_payload` (AES-256-GCM Base64), `status` (`PENDING`/`DISPATCHING`/`SENT`/`FAILED`/`AMBIGUOUS`), `attempt_count`, `usage_quota_date`, `otp_token_id`, `last_error`, `created_at`, `updated_at`, `sent_at`.

---

## 12. Data Flow Diagrams (DFD)

Complete Mermaid **Level 0 Context**, **Level 1 Subsystem**, and **Level 2 OTP/Outbox** Data Flow Diagrams are maintained in [`docs/final-submission/SYSTEM_DIAGRAMS.md`](SYSTEM_DIAGRAMS.md#3-data-flow-diagrams-dfd):
- **Level 0:** Illustrates external boundaries among Students, Recruiters, Admins, Firebase, Brevo SMTP, and external SMS providers around the core CampusJobs engine.
- **Level 1:** Traces validated identity tokens gating `D1` (`users/tokens`), `D2` (`student_profiles` + PDF filesystem), `D3` (`companies/jobs`), and `D4` (`applications`).
- **Level 2:** Details phone E.164 normalization, preflight `503` fail-closed check, `REQUIRES_NEW` lock/quota/outbox staging, out-of-transaction dispatch, and outcome reconciliation (`SENT` vs `AMBIGUOUS` vs `FAILED`).

---

## 13. Key Sequence Workflows

Five core production execution sequences are modeled in [`SYSTEM_DIAGRAMS.md`](SYSTEM_DIAGRAMS.md) and verified by integration tests:
1. **Standard Registration & Email Activation:** Input validation + `+91` pending phone capture -> `User(enabled=false, onboardingCompleted=true)` persisted -> `EmailVerificationToken(SHA-256)` saved -> `AFTER_COMMIT` async Brevo SMTP verification mail -> verify token -> `WelcomeEmailEventListener` sends welcome email -> login permitted.
2. **Google Firebase Sign-In & Onboarding Gate:** Frontend Firebase popup -> `POST /api/auth/firebase` -> creates user with `onboardingCompleted=false` -> client navigates to `/onboarding/mobile` (and direct protected API attempts receive `403 PHONE_ONBOARDING_REQUIRED`) -> user submits `+91` phone -> `POST /api/auth/onboarding/mobile` unlocks full portal access.
3. **Authenticated Phone Linking (`LINK_PHONE`):** User visits Profile -> `PhoneVerificationCard` requests `POST /api/auth/account/phone/request-otp` -> if SMS enabled in dev/prod, OTP issued bound to `(userId, normalizedPhone, purpose=LINK_PHONE)` -> verification updates `users.phone_number` + `phone_verified=true` (rejecting duplicate verified numbers with `409 Conflict` and never downgrading `RECRUITER`/`ADMIN` roles).
4. **Concurrency-Safe Student Profile Initialization:** Concurrent dashboard API calls invoke `StudentProfileInitializer.getOrCreateProfile(userId)` -> fast read check -> `requiresNewTx` locks `users` row (`findByIdForUpdate`) -> locking current read on `student_profiles` (`findByUserIdForUpdate`) -> single insert or clean return of sibling thread's committed row.
5. **Job Application & Recruiter Resume Download:** Student applies (`uk_application_student_job` guards duplicates) -> Recruiter reviews `GET /api/recruiters/applications`, shortlists/selects candidate, and downloads PDF via `GET /api/resumes/student/{studentId}` only after ownership validation.

---

## 14. Security Architecture & Defense-in-Depth

| Security Control | Implementation Details | Verified Protection |
|---|---|---|
| **Authentication & Revocation** | `JwtUtil`, `JwtAuthenticationFilter`, `User.tokenVersion` | Stateless HS256+ signatures; immediate token invalidation on password reset |
| **RBAC & Onboarding Gate** | `SecurityConfig` URL matchers + `@EnableMethodSecurity` (`@PreAuthorize`) + `OnboardingInterceptor` | Prevents vertical privilege escalation (`ADMIN` blocked at `/register`) and onboarding bypass |
| **IDOR Prevention** | `RecruiterService`, `RecruiterApplicationService`, `CompanyService`, `ResumeAccessService` | Scopes company/job/candidate/resume access strictly by owner or applicant relationship |
| **OTP & Token Cryptography** | `MessageDigest.isEqual`, `HmacSHA256`, `AES/GCM/NoPadding` (`SmsPayloadEncryptor`), `SecureRandom` | Defeats offline brute force on 6-digit OTPs, timing attacks, and plaintext DB exposure |
| **Purpose & Identity Binding** | `MobileOtpToken.purpose` (`LOGIN` / `LINK_PHONE`), `MobileOtpToken.userId`, `pendingPhoneNumber` | Blocks cross-flow replay and pre-registration phone hijacking |
| **File Upload Safety** | `FileStorageService` (`%PDF-` magic bytes, 5 MB cap, UUID filenames, `Path.normalize`) + `/uploads/**` denied | Prevents arbitrary file upload, XSS-via-HTML upload, and path traversal |
| **Transport & Header Hardening** | CORS allowlist, HSTS, `X-Frame-Options: DENY`, `nosniff`, CSP, `Referrer-Policy` | Enforced in both `SecurityConfig.java` and `frontend/vercel.json` |
| **Frontend XSS & CSV Safety** | `toSafeHttpUrl` / `isSafeExternalUrl`, `escapeCsvCell` (`Reports.jsx`), zero raw token logs | Blocks `javascript:` href injection and Excel CSV formula execution |

---

## 15. Concurrency & Distributed Reliability Engineering

CampusJobs addresses three real-world concurrency hazards directly in persistence and service orchestration:
1. **TiDB `REPEATABLE READ` Stale Snapshot Hazard (`StudentProfileInitializer`):** After waiting on a parent row lock (`findByIdForUpdate`), a non-locking select under `REPEATABLE READ` still reads the transaction's initial MVCC snapshot and misses a profile just committed by the previous lock holder. Switching the post-lock lookup to `findByUserIdForUpdate` (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) enforces a current read in MySQL/TiDB, eliminating redundant duplicate-key inserts (`SQL Error 1062`), validated under multi-threaded stress tests (`StudentProfileConcurrencyIntegrationTest`).
2. **Cross-Instance OTP Serialization & Quota Atomicity:** Single-JVM `ConcurrentHashMap` mutexes and in-memory daily counters fail across horizontally scaled Render instances or restarts. `PhoneOtpLock` (`phone_otp_locks`) provides a persistent per-phone lock row across containers, and `SmsDailyUsage` (`sms_daily_usage`) uses single-statement conditional SQL updates (`sent_count < limit`).
3. **Out-of-Transaction SMS Dispatch:** Database locks and HikariCP connections are held strictly for microsecond state persistence (`PENDING` outbox row creation), then released prior to Twilio HTTP execution—eliminating thread/connection exhaustion when upstream SMS APIs degrade.

---

## 16. Mobile OTP & Indian `+91` DLT Compliance Architecture

- **Input Normalization:** Accepts `+91 9876543210`, `98765-43210`, `(+91) 98765-43210`, `9876543210`, standardizing to `+91XXXXXXXXXX` (`[6-9]\d{9}`), while rejecting non-Indian 10-digit defaults unless formatted with an explicit allowed international prefix configured in `app.sms.allowed-country-codes`.
- **Resend, Cooldown & Brute-Force Caps:** Atomic DB updates (`consumeValidOtp`, `incrementFailedAttempts`) ensure single-use OTP consumption under concurrent submit bursts, lock tokens after maximum failed attempts, enforce cooldown (`60s`), hourly request caps, and resend bounds.
- **Cost Protection:** `app.sms.daily-limit <= 0` fails closed (`503`), production without Twilio credentials fails closed (`503`), and timeouts mark `AMBIGUOUS` without refunding uncertain provider calls.

---

## 17. REST API Specification Summary

The full route inventory across `/api/auth`, `/api/students`, `/api/applications`, `/api/resumes`, `/api/recruiters`, `/api/companies`, `/api/admin`, and `/actuator/health` is documented in [`docs/api-docs.md`](../api-docs.md). All error responses conform to structured JSON payloads handled cleanly by `GlobalExceptionHandler` (`400`, `401`, `403`, `404`, `409`, `429`, `503`) with zero stack-trace leakage.

---

## 18. Frontend Architecture & UI/UX Engineering

- **Modular React 18 Architecture:** Organized into `src/api/` (Axios interceptors), `src/context/` (`AuthContext`), `src/services/` (feature API clients), `src/utils/` (pure formatting, validation & dashboard helpers), `src/components/` (`auth/PhoneVerificationCard`, `ui/*`, `jobs/*`, `dashboard/*`, `recruiter/*`), and `src/pages/` across role namespaces.
- **Form Ergonomics & Responsive Layouts:** `RegisterPage.jsx` validates Role, Full Name, Email, `+91` Mobile Number, Password (`>= 8`), and Confirm Password live and maps backend field-level HTTP `400` responses onto exact inputs. All portal dashboards use Tailwind responsive grids, mobile navigation drawers, loading skeletons, empty states, and section-isolated error recovery (`Promise.allSettled` + stale-request sequence guards).
- **Resilient Auth Routing:** `ProtectedRoute` enforces role matching and redirects incomplete onboarding users cleanly to `/onboarding/mobile` while avoiding forced logout loops on benign state transitions.

---

## 19. DevOps, Cloud Deployment & Environment Configuration

- **GitHub Source of Truth (`main`):** Clean commit history separating concurrency fixes (`222f388`, `5a22849`), Phase 4A OTP hardening (`bbd35a7`), mandatory onboarding (`06d6669`), phone linking (`89a8838`), SMS outbox architecture (`d356426`), and academic documentation.
- **Backend Container (Render via `backend/Dockerfile`):** Runs under a non-root `spring` user with `/var/data/uploads` persistent disk mount, `SPRING_PROFILES_ACTIVE=prod`, TiDB SSL JDBC parameters (`serverTimezone=UTC`, `useSSL=true`), and `/actuator/health` liveness probing.
- **Frontend Edge CDN (Vercel via `frontend/vercel.json`):** Builds Vite production bundles automatically and attaches security headers + SPA history rewrites.
- **Environment Hygiene:** Real `.env*` secrets are strictly excluded by `.gitignore`; sanitized templates reside in `.env.example`, `.env.production.example`, `frontend/.env.example`, and `frontend/.env.production.example`.

---

## 20. Testing Strategy & Verified Results

Multi-layered automated verification executed after code changes:

| Suite | Scope Covered | Latest Verified Result |
|---|---|---|
| **Maven Backend Full Suite (`mvn clean test -f backend/pom.xml`)** | Unit, DTO Validation, SecurityConfig/JWT, `@WebMvcTest` Controllers, `StudentProfileInitializer` Concurrency, `WelcomeEmailIntegrationTest`, `MobileOtpHardeningIntegrationTest`, `MandatoryPhoneOnboardingIntegrationTest`, `AccountPhoneLinkingIntegrationTest`, `SmsArchitectureIntegrationTest` | **332 Tests Run, 0 Failures, 0 Errors, 0 Skipped (BUILD SUCCESS)** |
| **Frontend Validation Unit Tests (`node --test frontend/src/utils/authValidation.test.mjs`)** | Indian `+91` normalization, non-Indian rejection, backend `400`/`401`/`403`/`429`/`503` error extraction | **3 Tests Run, 3 Passed, 0 Failed** |
| **Frontend Production Bundle (`npm run build`)** | Full Vite ESM transformation, tree-shaking & asset compilation | **2536 modules compiled cleanly (`dist/` generated)** |
| **Live Cloud Probes** | Render `/actuator/health` & Vercel HTTPS production SPA | **Verified Live HTTP 200 (after deployment sync)** |

---

## 21. Production Incidents & Engineering Case Studies

### Case Study 1: Eliminating Redundant TiDB Duplicate Inserts on `student_profiles`
- **Symptom:** Under concurrent dashboard load for newly logged-in students, a sibling thread encountered `SQL Error 1062` before falling back to recovery.
- **Root Cause:** After locking the parent `users` row, `StudentProfileInitializer` performed a non-locking read (`findWithUserByUserId`), which under TiDB `REPEATABLE READ` read a stale pre-lock snapshot.
- **Fix & Validation:** Added `findByUserIdForUpdate` (`PESSIMISTIC_WRITE`) in `StudentProfileRepository` and updated `StudentProfileInitializer`, preserving existing profiles and multi-thread test coverage.

### Case Study 2: Resolving Timezone Clock Skew Between `OtpDispatchCoordinator` and `AuthService`
- **Symptom:** During Phase 4B integration testing on an IST (`+05:30`) host, newly staged OTP tokens were rejected immediately on verification as expired (`401 OTP has expired`).
- **Root Cause:** `OtpDispatchCoordinator` initialized its default `Clock` to `Clock.systemUTC()`, writing UTC timestamps into `MobileOtpToken.expiry` (`+5 min`), while `AuthService` compared against `LocalDateTime.now()` (`+05:30` IST — 5.5 hours ahead).
- **Fix & Validation:** Updated `OtpDispatchCoordinator`'s default constructor to `Clock.systemDefaultZone()` for `LocalDateTime` consistency while explicitly retaining `ZonedDateTime.now(clock).withZoneSameInstant(ZoneOffset.UTC).toLocalDate()` for `sms_daily_usage` UTC quota alignment. All 332 backend tests passed cleanly immediately afterward.

---

## 22. Comparison of Indian `+91` SMS Providers

A detailed engineering and regulatory comparison across **Twilio**, **MSG91**, **Fast2SMS**, and **AWS SNS**—covering per-SMS Indian pricing tiers, mandatory **TRAI DLT** Principal Entity/Header/Template scrubbing compliance, API complexity, delivery webhook capabilities, and the exact manual Render activation checklist—is documented in [`INDIAN_SMS_DLT_AND_ACTIVATION_GUIDE.md`](INDIAN_SMS_DLT_AND_ACTIVATION_GUIDE.md).

---

## 23. Challenges Faced & Engineering Resolutions

1. **Protecting Free-Tier SMS Budget Without Breaking Login/Linking UX:** Resolved via fail-closed `503` service guards, separate `pending_phone_number` vs `phone_number` columns, and clear non-blocking status indicators in `PhoneVerificationCard.jsx`.
2. **Legacy Google User Compatibility on Mandatory Onboarding Rollout:** Resolved via tri-state `Boolean onboardingCompleted` (`null` -> legacy complete; `false` -> onboarding required; `true` -> completed), preventing forced disruption to existing production accounts.
3. **Resilient Cross-Origin Session Handling on Refresh/Timeout:** Solved via Axios response interceptors paired with `AuthContext` custom window events (`auth:unauthorized`, `auth:onboarding-required`) and Vercel SPA rewrite rules (`vercel.json`).
4. **TLS Certificate Verification Issues on Windows Git Push (`schannel`):** Diagnosed as OS Schannel root trust store behavior; mitigated cleanly without disabling TLS verification by explicitly pushing over Git OpenSSL HTTP/1.1 (`-c http.sslBackend=openssl -c http.version=HTTP/1.1`).

---

## 24. Author Ownership & Engineering Contributions

Designed, implemented, hardened, tested, documented, and deployed end-to-end by **Nilay Bhamare**:
- Architected the 11-entity relational database model and Spring Data JPA repositories/specifications.
- Engineered all backend REST controllers, JWT/RBAC security filters, file magic-byte storage, async Brevo email listeners, TiDB concurrency locking, and decoupled AES-256-GCM SMS outbox infrastructure.
- Built the complete React 18 + Tailwind CSS frontend spanning public auth/onboarding routes and Student, Recruiter, and Admin portals.
- Authored 332 backend automated tests, frontend validation tests, Docker/cloud deployment manifests, and academic submission documentation.

---

## 25. Future Enhancements Roadmap

Aligned with [`FEATURE_ROADMAP.md`](../../FEATURE_ROADMAP.md) and production evolution goals:
1. **TRAI DLT Registration & Multi-Provider SMS Adapter:** Register institutional DLT header/template and add an `SmsService` implementation for MSG91 or AWS SNS for lower domestic `+91` SMS tariffs.
2. **Flyway / Liquibase Versioned Migrations:** Baseline TiDB tables and switch Hibernate from `ddl-auto=update` to `validate`.
3. **Cloud Object Storage (`FileStorageService` -> S3 / R2):** Replace local disk PDF persistence with signed private cloud bucket URLs for multi-node horizontal backend scaling.
4. **Dedicated Persistent Admin Audit Entity & Recruiter Notifications:** Persist explicit immutable `audit_events` rows on sensitive mutations and send email alerts when application statuses transition.

---

## 26. Conclusion

**CampusJobs** successfully transforms campus placement management from error-prone manual spreadsheets into a hardened, cloud-deployed multi-tenant platform. Through strict role-based security, IDOR-protected resume streaming, TiDB repeatable-read concurrency correctness, mandatory contact onboarding without identity spoofing, and a decoupled AES-256-GCM OTP outbox architecture verified by **332 passing backend tests**, the system meets real-world enterprise software engineering standards while remaining cleanly demonstrable and extensible.

---

## 27. References

1. Spring Boot 3.2 Reference Documentation — *Spring Security, Spring Data JPA, Transaction Management*: https://docs.spring.io/spring-boot/docs/3.2.5/reference/html/
2. OWASP Application Security Verification Standard (ASVS) & Cheat Sheet Series (*IDOR, File Upload, JWT, Formula Injection*): https://cheatsheetseries.owasp.org/
3. NIST Special Publication 800-63B — *Digital Identity Guidelines: Authentication & One-Time Passwords*
4. TiDB Documentation — *Transaction Isolation Levels & Pessimistic Locking (`SELECT ... FOR UPDATE`)*: https://docs.pingcap.com/tidb/stable/pessimistic-transaction
5. TRAI TCCCPR 2018 — *Distributed Ledger Technology (DLT) Commercial SMS Compliance Framework in India*
6. React 18, Vite 5 & Tailwind CSS Documentation: https://react.dev/ | https://vitejs.dev/
7. Richardson, Chris — *Microservices Patterns: Transactional Outbox Pattern*: https://microservices.io/patterns/data/transactional-outbox.html
