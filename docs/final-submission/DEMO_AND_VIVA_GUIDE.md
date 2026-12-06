# CampusJobs — Live Demonstration Checklist & Viva Voce Preparation Guide

---

## Part A: Structured 10–15 Minute Project Demonstration Checklist

### Pre-Demo Verification (2 Minutes Before Panel Presentation)
1. Confirm backend liveness: open `https://campus-job-veqq.onrender.com/actuator/health` and show `{"status":"UP"}`.
2. Open frontend live URL: `https://campus-job-amber.vercel.app` (clean light theme, zero console errors).
3. Keep prepared browser tabs/accounts ready (a verified Student account, a Recruiter account, and Admin account).
4. Optional IDE backup: keep terminal ready to demonstrate `mvn clean test -f backend/pom.xml` (**332 tests passing**) and `npm --prefix frontend run build`.

---

### Minutes 0–2: Problem Statement & Public Portal Walkthrough
- Show `HomePage.jsx` at `https://campus-job-amber.vercel.app`: explain the three-portal placement ecosystem (**Student**, **Recruiter**, **Administrator**).
- Explain core problem solved: replacing fragmented spreadsheets/Google Forms with a secure, RBAC-enforced, concurrency-safe campus hiring platform.

### Minutes 2–5: Authentication, Registration & Mandatory Phone Capture
- Navigate to `/register`:
  - Point out **Student / Recruiter role selector** (explain why `ADMIN` self-registration is blocked server-side in `AuthService` to prevent privilege escalation).
  - Show **Mandatory Mobile Number (`+91`)** field, live normalization validation (`+91 9876543210` / `98765-43210`), and **Confirm Password**.
  - Explain how registration saves contact info strictly into `users.pending_phone_number` (keeping `phone_verified=false`) and sends a real verification email via **Brevo SMTP** (`EmailVerificationToken` stores SHA-256 hash only).
- Show **Login & Google OAuth (`Firebase Auth`)**:
  - Explain how first-time Google users are routed to `/onboarding/mobile` and gated server-side by `OnboardingInterceptor` (`HTTP 403 PHONE_ONBOARDING_REQUIRED`), while existing legacy users continue unaffected.

### Minutes 5–8: Student Portal & Concurrency-Safe Profile/Resume Flow
- Log in as **Student**:
  - Show `StudentDashboard`: summary KPIs, profile completion progress, latest active opportunities, and recent applications.
  - Navigate to **My Profile**:
    - Demonstrate **PhoneVerificationCard** (`PENDING` vs `VERIFIED` state, fail-closed `503` notice when paid SMS is intentionally disabled in production).
    - Mention `StudentProfileInitializer` (`SELECT ... FOR UPDATE` + `findByUserIdForUpdate` TiDB repeatable-read current-read fix).
  - Navigate to **Upload Resume**: upload a valid PDF (mention server-side `%PDF-` magic byte verification, `<= 5 MB` limit, UUID disk filename, and protected download via `/api/resumes/student/{studentId}`).
  - Navigate to **Jobs** -> search/filter by title, location, work mode, or salary -> view `JobDetails` -> click **Apply Now** (`POST /api/applications/{jobId}` protected by unique constraint `uk_application_student_job`) -> inspect **My Applications** and **Withdraw** (`DELETE`).

### Minutes 8–11: Recruiter Portal & Ownership Isolation (IDOR Protection)
- Log in as **Recruiter**:
  - Show `RecruiterDashboard`: active job metrics, pipeline breakdown (`Pending`, `Shortlisted`, `Selected`, `Rejected`).
  - Open **Company Profile** -> show company ownership binding and `PhoneVerificationCard`.
  - Show **Post Job** & **Manage Jobs** (`PUT` / `DELETE` owned jobs only).
  - Open **Recruiter Applications** -> shortlist/select/reject a candidate -> click candidate to view `CandidateDetails` and securely download PDF resume (`ResumeAccessService` verifies candidate actually applied to one of the recruiter's own jobs).

### Minutes 11–13: Admin Governance, Analytics & Audit Logs
- Log in as **Admin**:
  - Show `AdminDashboard` summary metrics.
  - Open **Manage Users**: filter by role/status and demonstrate enable/disable user account (`PATCH /api/admin/users/{id}/status` — role cannot be modified).
  - Open **Placement Analytics** (`Recharts` Area/Bar/Pie visualizations), **Reports** (with CSV export sanitized against spreadsheet formula injection), and **Audit Logs**.

### Minutes 13–15: Engineering Architecture, Security & Automated Test Verification
- Summarize database ER schema (11 tables), decoupled AES-256-GCM SMS Outbox architecture, and show **332 Maven tests passing** + Vite build output.

---

## Part B: 34 Panel Viva Voce Questions & Model Answers

### Section 1: Architecture & Tech Stack
1. **Q: Why did you choose Spring Boot 3.2.5 (Java 17) with React + Vite instead of a monolithic server-rendered template engine?**
   **A:** Decoupling the stateless Spring Boot REST API from the React SPA enables independent cloud scaling (Vercel Edge CDN for React static assets, Render container for Java API), strict CORS/CSP security boundaries, clean DTO validation contracts, and multi-client readiness.
2. **Q: Why does CampusJobs use stateless JWT authentication instead of HTTP `JSESSIONID` cookies?**
   **A:** With `SessionCreationPolicy.STATELESS`, Render backend containers do not store sticky in-memory session state, making horizontal scaling effortless across cross-origin domains (`campus-job-amber.vercel.app` -> `campus-job-veqq.onrender.com`). Revocation on password reset is handled via `users.token_version` verified by `JwtAuthenticationFilter`.
3. **Q: Why did you choose TiDB Cloud Serverless (MySQL 8 compatible) for production database hosting?**
   **A:** TiDB provides MySQL 8 wire compatibility with standard Spring Data JPA/Hibernate `MySQL8Dialect`, distributed ACID transactions, TLS transport security, and generous serverless tier support while matching local MySQL 8 development semantics.
4. **Q: Why do you keep Hibernate's `spring.jpa.open-in-view=false`?**
   **A:** Keeping OSIV disabled prevents lazy-loading SQL queries from executing inside HTTP view rendering threads, avoids holding HikariCP database connections during JSON serialization, and forces services (`ResumeAccessService`, `ApplicationService`, `StudentService`) to fetch required associations explicitly inside `@Transactional` boundaries.

### Section 2: Authentication, Onboarding & Account Security
5. **Q: Why do you reject `ADMIN` role selection on `POST /api/auth/register`?**
   **A:** Allowing self-registration with `role="ADMIN"` is a classic privilege-escalation vulnerability. `AuthService.register` permits only `STUDENT` and `RECRUITER`. Admin accounts are provisioned exclusively through a gated opt-in `AdminBootstrapRunner` controlled by environment variables.
6. **Q: How are passwords and sensitive verification tokens stored in the database?**
   **A:** Passwords are salted and hashed with `BCryptPasswordEncoder`. Email verification tokens (`EmailVerificationToken`) and password reset tokens (`PasswordResetToken`) are stored strictly as SHA-256 digests (`tokenHash` length 64), and mobile OTPs are stored strictly as HMAC-SHA256 digests (`otpHash`). Raw secrets or tokens are never persisted or logged.
7. **Q: What happens to existing JWT tokens when a user resets their password?**
   **A:** `AuthService.resetPassword` increments `user.tokenVersion`. `JwtAuthenticationFilter` embeds `tokenVersion` inside JWT claims and validates it against the user row on each request, immediately invalidating previously issued tokens.
8. **Q: Why do you store registration/onboarding mobile numbers in `pending_phone_number` instead of `phone_number`?**
   **A:** Storing an unverified user-supplied phone number directly in `users.phone_number` (which backs OTP login) would allow an attacker to pre-claim someone else's phone number or bypass identity proof. `users.phone_number` holds **only** OTP-verified phones (`phone_verified = true`), while unverified contact claims stay isolated in `pending_phone_number`.
9. **Q: How does mandatory mobile onboarding work for Google Sign-In users without breaking legacy accounts?**
   **A:** `users.onboarding_completed` uses a tri-state `Boolean`: newly created Google/email users start with `false` until submitting `POST /api/auth/onboarding/mobile`, whereas existing legacy TiDB rows have `null`. `User.isPhoneOnboardingRequired()` treats only `Boolean.FALSE` as requiring onboarding (`Boolean.FALSE.equals(onboardingCompleted)`), preserving 100% backward compatibility.
10. **Q: What prevents an un-onboarded Google user from bypassing the frontend redirect and calling student/recruiter APIs via curl/Postman?**
    **A:** `OnboardingInterceptor` intercepts `/api/students/**`, `/api/recruiters/**`, and `/api/applications/**` server-side and returns `HTTP 403` with `{"code":"PHONE_ONBOARDING_REQUIRED"}` whenever `AppUserDetails.isPhoneOnboardingRequired()` is true, while permitting `/api/auth/onboarding/mobile` and auth endpoints.

### Section 3: Mobile OTP Cryptography & Decoupled SMS Outbox Architecture
11. **Q: Why did you upgrade OTP hashing from plain SHA-256 to HMAC-SHA256?**
    **A:** Because a 6-digit OTP has only $10^6$ possible values, unsalted or plain SHA-256 hashes (even bound to a phone number) could be brute-forced offline if a database backup leaked. HMAC-SHA256 binds `(phone + ":" + otp)` with a server-side secret (`OTP_HASH_SECRET`) and uses constant-time `MessageDigest.isEqual` verification.
12. **Q: Why is `MOBILE_OTP` purpose isolation (`LOGIN` vs `LINK_PHONE`) necessary?**
    **A:** Without `purpose` and `userId` binding on `MobileOtpToken`, a `LOGIN` OTP could be replayed on an authenticated account-linking endpoint or vice versa. `AuthService.validateAndConsumeOtpToken` enforces exact `purpose` and `userId` matching before consuming the token.
13. **Q: Why is external SMS HTTP dispatch placed strictly OUTSIDE database transactions?**
    **A:** Holding a `@Transactional` connection and `SELECT ... FOR UPDATE` row lock across a 10–30 second external HTTPS call to Twilio exhausts HikariCP connection pools under latency spikes and increases lock-wait timeouts on TiDB. Instead, `OtpDispatchCoordinator` runs microsecond local DB work (`REQUIRES_NEW` Tx 1) to stage an encrypted `SmsOutboxMessage`, releases locks/connections, executes Twilio HTTP I/O cleanly outside transactions, and records outcomes in `REQUIRES_NEW` Tx 2/Tx 3.
14. **Q: Why is the SMS outbox message payload encrypted with AES-256-GCM before saving to `sms_outbox_messages`?**
    **A:** Because an SMS outbox payload contains the live plaintext 6-digit OTP code until dispatched. Encrypting it with authenticated `AES/GCM/NoPadding` (`SmsPayloadEncryptor`) ensures database administrators or read replicas cannot read active OTP codes from the outbox table.
15. **Q: How do you handle a network timeout during external SMS dispatch (`AMBIGUOUS`)?**
    **A:** When Twilio throws a socket/read timeout (`ResourceAccessException`), Twilio may still have received and delivered the SMS. Automatically deleting the OTP or refunding the daily quota would either break legitimate user verification or allow double-spending/spam retries. Therefore `TwilioSmsService` returns `SmsDeliveryStatus.AMBIGUOUS`: `OtpDispatchCoordinator` marks outbox `AMBIGUOUS`, preserves the valid OTP token so the user can still verify if the SMS arrives, and keeps the quota unit consumed.
16. **Q: How does global daily SMS rate limiting work across multiple backend containers?**
    **A:** `SmsDailyUsage` tracks aggregate sends per UTC calendar date in the shared TiDB database (`sms_daily_usage`). `incrementIfBelowLimit` executes an atomic conditional `UPDATE ... SET sent_count = sent_count + 1 WHERE usage_date = :date AND sent_count < :limit`.
17. **Q: What bug did your integration tests catch regarding `LocalDateTime` clocks in `OtpDispatchCoordinator`?**
    **A:** Originally `OtpDispatchCoordinator` defaulted its clock to `Clock.systemUTC()`, whereas `AuthService` evaluated expiry with `LocalDateTime.now()` (local timezone `+05:30` IST during local runs). That caused OTP expiry timestamps to appear 5.5 hours in the past during verification! Fixing `OtpDispatchCoordinator` to use `Clock.systemDefaultZone()` for entity `LocalDateTime` fields while still deriving `quotaDate` via `ZonedDateTime.now(clock).withZoneSameInstant(ZoneOffset.UTC).toLocalDate()` resolved all 9 OTP test failures immediately.
18. **Q: How does `EnvConfigValidator` ensure production never runs with weak defaults or unconfigured SMS secrets?**
    **A:** On `@Profile("prod")` startup (`@PostConstruct`), `EnvConfigValidator` validates `JWT_SECRET` length/non-placeholder, DB credentials, `FIREBASE_PROJECT_ID`, HTTPS `CORS_ALLOWED_ORIGINS`, positive SMS quota, and requires `OTP_HASH_SECRET` whenever real SMS credentials are enabled — failing startup immediately rather than exposing insecure endpoints.

### Section 4: Database Concurrency & TiDB Engineering
19. **Q: Explain the SQL Error 1062 bug in `StudentProfileInitializer` on TiDB and how you solved it.**
    **A:** Two parallel student dashboard requests (`GET /api/students/profile` + `GET /api/applications`) could simultaneously arrive for a brand-new student without a `student_profiles` row. Even after acquiring `userRepository.findByIdForUpdate(userId)`, a plain JPA read (`findWithUserByUserId`) inside TiDB's `REPEATABLE READ` snapshot isolation could see a stale pre-lock snapshot missing the just-committed profile from Thread A, causing Thread B to attempt a duplicate insert and trigger SQL error `1062` (Unique constraint violation). Replacing that post-lock read with a locking current read (`findByUserIdForUpdate`, `PESSIMISTIC_WRITE`) forces TiDB to read the latest committed state after lock acquisition, eliminating duplicate inserts cleanly while retaining the `DataIntegrityViolationException` fallback as defense-in-depth.
20. **Q: Why does `StudentProfileInitializer` execute inside `Propagation.REQUIRES_NEW`?**
    **A:** If a `DataIntegrityViolationException` occurs on insert in Hibernate/JPA, the active EntityManager and transaction are marked rollback-only. Running initialization in an isolated `REQUIRES_NEW` transaction (`TransactionTemplate`) contains any constraint failure so the outer HTTP request/transaction never suffers `UnexpectedRollbackException` and can cleanly read the committed row.
21. **Q: How are duplicate job applications prevented under concurrent clicks?**
    **A:** Both at the application layer (`applicationRepository.existsByStudentIdAndJobId`) and at the relational schema layer (`@UniqueConstraint(name = "uk_application_student_job", columnNames = {"student_id", "job_id"})`), with `DataIntegrityViolationException` mapped cleanly to a domain `400` response instead of an unhandled `500`.

### Section 5: RBAC, File Uploads & Portal Security
22. **Q: How do you prevent IDOR (Insecure Direct Object Reference) when recruiters access student resumes or candidate details?**
    **A:** `ResumeAccessService.getAuthorizedResume(studentId)` checks role strictly: `ADMIN` is allowed; `STUDENT` is allowed **only** if `profile.user.id` matches the authenticated user; `RECRUITER` is allowed **only** if `applicationRepository.existsByStudentIdAndJobRecruiterId(profile.getId(), currentUser.getId())` returns true (meaning the student actually applied to a job owned by that recruiter). Similarly `RecruiterApplicationService` scopes candidate and status endpoints strictly to jobs owned by `getCurrentRecruiter()`.
23. **Q: How is resume PDF upload secured against malicious file uploads and path traversal?**
    **A:** Three layers: (1) servlet + service-side 5 MB size check; (2) `%PDF-` magic-byte header inspection in `FileStorageService.isPdfMagicBytes` (never trusting client `Content-Type` alone); (3) random UUID `.pdf` filename ignoring user filenames, normalized path verification against `rootLocation`, HTTP `/uploads/**` blocked (`denyAll`), and downloads served through `ResumeAccessController` with `Content-Disposition: attachment` and `X-Content-Type-Options: nosniff`.
24. **Q: How do you protect Admin CSV exports from Excel Formula Injection?**
    **A:** In `Reports.jsx`, `escapeCsvCell` prefixes any cell starting with `=`, `+`, `-`, `@`, `\t`, or `\r` with a leading single quote (`'`) and wraps fields in RFC-4180 escaped double quotes.
25. **Q: How do you protect recruiter/student company website or LinkedIn links against `javascript:` XSS URLs?**
    **A:** Frontend views (`CandidateDetails.jsx`, `JobDetails.jsx`) validate external links through `URL` parsing (`toSafeHttpUrl` / `isSafeExternalUrl`), permitting strictly `http:` and `https:` protocols.
26. **Q: Can an Admin accidentally escalate another user's role via the Admin dashboard?**
    **A:** No. `AdminController.updateUserStatus` (`PATCH /api/admin/users/{id}/status`) accepts `UserStatusRequest` containing only `boolean enabled`; `AdminService` never mutates `user.role`.

### Section 6: Frontend & Cloud Operations
27. **Q: How does the React frontend stay resilient if one dashboard API fails temporarily?**
    **A:** `StudentDashboard.jsx`, `RecruiterDashboard.jsx`, and `AdminDashboard.jsx` track independent section loading/error states via `Promise.allSettled` or isolated async sequences with stale-request sequence counters (`seqRef`) and `mountedRef` guards, so one failing widget never blanks the entire page or causes stale UI flashes.
28. **Q: How does Axios handle expired JWT tokens and mandatory phone onboarding globally?**
    **A:** `api.js` injects the Bearer token from `localStorage` automatically and intercepts responses: `401` dispatches an `auth:unauthorized` event triggering clean `AuthContext` logout; `403` with `code === 'PHONE_ONBOARDING_REQUIRED'` dispatches `auth:onboarding-required` so React Router redirects immediately to `/onboarding/mobile`.
29. **Q: Why is `vercel.json` needed for a React Router SPA?**
    **A:** Without a rewrite rule routing non-asset paths back to `/index.html`, refreshing deep browser routes like `/jobs/42` or `/onboarding/mobile` on Vercel CDN returns a 404. `vercel.json` also attaches HTTP security headers (`CSP`, `X-Frame-Options`, `X-Content-Type-Options`).
30. **Q: Why is email dispatch asynchronous (`@Async`) with transactional event listeners?**
    **A:** Sending emails inside a user registration transaction would delay the HTTP response by SMTP latency and risk rolling back DB registration on transient SMTP errors (or firing emails for transactions that later roll back). Using `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` with a bounded `mailTaskExecutor` ensures emails fire **only** after DB commit and never block HTTP threads.

### Section 7: Compliance, Testing & Future Roadmap
31. **Q: Why is paid SMS kept disabled during academic evaluation, and how does the UI communicate that?**
    **A:** Running live SMS gateways in public demos risks wallet depletion and abuse. Therefore `SmsManagerService` fails closed (`503`) in production when unconfigured, `PhoneVerificationCard.jsx` gracefully displays `"Unverified — SMS Disabled"` without crashing, and developers can switch it on purely through environment variables + DLT registration.
32. **Q: What automated testing layers verify CampusJobs?**
    **A:** **332 Maven backend tests** (unit tests for crypto/rate-limiting/services, `@WebMvcTest` controller validation/security checks, full `@SpringBootTest` H2 integration tests covering TiDB concurrency, email flows, onboarding gate, phone linking, and encrypted outbox behavior) plus **3 frontend Node utility tests** (`authValidation.test.mjs`) and Vite production bundle verification.
33. **Q: How would you migrate `ddl-auto=update` to zero-downtime schema migrations for enterprise scale?**
    **A:** Add **Flyway** or **Liquibase** versioned SQL scripts (`V1__baseline.sql`, etc.), baseline the existing TiDB schema, and switch `DDL_AUTO` from `update` to `validate` in production so schema drift fails fast at startup.
34. **Q: How can local resume disk storage scale horizontally across multiple backend nodes?**
    **A:** Because `FileStorageService` encapsulates all file reads/writes behind `store()`, `loadAsResource()`, and `delete()`, swapping Render Persistent Disk for Amazon S3 or Cloudflare R2 requires changing only `FileStorageService` while keeping `ResumeAccessService` ownership checks intact.
