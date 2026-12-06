# CampusJobs REST API Reference

Base URLs:
- Local Dev: `http://localhost:8080`
- Production (Render): `https://campus-job-veqq.onrender.com`

Authentication: JWT Bearer token (`Authorization: Bearer <token>`), stateless sessions (`SessionCreationPolicy.STATELESS`). In production, Swagger UI is restricted to `ADMIN` unless configured otherwise.

---

## 1. Authentication, Onboarding & Phone Linking (`/api/auth`)

| Method | Endpoint | Access | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register `STUDENT` or `RECRUITER` (`ADMIN` self-registration rejected). Requires valid `+91` Indian mobile number (`phoneNumber` stored in `pending_phone_number`, never pre-verified). Triggers async email verification token. |
| `POST` | `/api/auth/login` | Public | Authenticate verified email + password; returns JWT and user metadata (`phoneOnboardingRequired`, `phoneVerified`, `pendingPhoneNumber`). |
| `POST` | `/api/auth/firebase` | Public | Verify Firebase ID token for Google Sign-In. Sets `onboardingCompleted=false` on newly created users until phone onboarding completes; preserves legacy users. |
| `POST` | `/api/auth/onboarding/mobile` | Authenticated | Complete mandatory `+91` contact capture for incomplete onboarding accounts and unlock portal APIs. |
| `GET` | `/api/auth/account/phone-status` | Authenticated | Retrieve authenticated user's `phoneNumber`, `pendingPhoneNumber`, `phoneVerified`, `phoneOnboardingRequired`, and masked display state. |
| `POST` | `/api/auth/account/phone/request-otp` | Authenticated | Issue HMAC-SHA256 `LINK_PHONE` OTP tied to authenticated `userId` and phone; fails closed (`503`) if SMS dispatch is disabled in prod. |
| `POST` | `/api/auth/account/phone/verify-otp` | Authenticated | Verify `LINK_PHONE` OTP with single-use atomic consumption, enforce unique verified phone (`409` on conflict), mark `phoneVerified=true`, preserve existing role. |
| `POST` | `/api/auth/mobile/request-otp` | Public | Request `LOGIN` OTP via `OtpDispatchCoordinator` (DB phone lock, cooldown, hourly/resend caps, UTC daily quota, AES-256-GCM outbox). Fails closed (`503`) when SMS is disabled in prod. |
| `POST` | `/api/auth/mobile/verify-otp` | Public | Verify `LOGIN` OTP, atomically mark consumed, issue JWT. Rejects cross-purpose `LINK_PHONE` tokens. |
| `POST` | `/api/auth/verify-email` | Public | Confirm email token and activate account (`enabled=true`), publishing post-verification welcome email event. |
| `POST` | `/api/auth/resend-verification` | Public | Resend email verification link (anti-enumeration safe response). |
| `POST` | `/api/auth/forgot-password` | Public | Issue SHA-256 password reset link via SMTP; skips synthetic `@phone.campusjobs.local` accounts. |
| `POST` | `/api/auth/reset-password` | Public | Validate single-use reset token, update BCrypt password, increment `tokenVersion` to invalidate existing JWTs. |

Note: Authenticated accounts with `phoneOnboardingRequired = true` receive HTTP `403` (`code: PHONE_ONBOARDING_REQUIRED`) on `/api/students/**`, `/api/recruiters/**`, and `/api/applications/**` via `OnboardingInterceptor`.

---

## 2. Student Portal (`/api/students`, `/api/applications`, `/api/resumes`)

| Method | Endpoint | Access | Description |
|---|---|---|---|
| `GET` | `/api/students/overview` | `STUDENT` | Student overview dashboard readiness payload. |
| `GET` | `/api/students/profile` | `STUDENT` | Get authenticated student's profile (idempotent concurrency-safe `StudentProfileInitializer`). |
| `POST` | `/api/students/profile` | `STUDENT` | Save or update student profile (`department`, `branch`, `cgpa`, `skills`, `graduationYear`, URLs). |
| `POST` | `/api/students/profile/resume` | `STUDENT` | Upload PDF resume (`multipart/form-data`, field `resume`, `<= 5 MB`, `%PDF-` magic-byte check, UUID disk filename). |
| `DELETE` | `/api/students/profile/resume` | `STUDENT` | Delete stored resume metadata and physical PDF file. |
| `GET` | `/api/students/jobs` | `STUDENT`, `RECRUITER`, `ADMIN` | Paginated, sorted, filtered job search (`title`, `location`, `salaryMin`, `salaryMax`, `skills`, `companyId`, `employmentType`, `workMode`). |
| `GET` | `/api/students/jobs/{id}` | `STUDENT`, `RECRUITER`, `ADMIN` | Retrieve detailed active job view. |
| `GET` | `/api/students/jobs/active/list` | `STUDENT`, `RECRUITER`, `ADMIN` | Unpaginated active job list. |
| `POST` | `/api/applications/{jobId}` | `STUDENT` | Apply to an active job prior to deadline; prevents duplicate submissions via DB unique constraint `(student_id, job_id)`. |
| `GET` | `/api/applications` | `STUDENT` | List authenticated student's applications. |
| `DELETE` | `/api/applications/{applicationId}` | `STUDENT` | Withdraw own `PENDING` application. |
| `GET` | `/api/resumes/student/{studentId}` | `STUDENT`, `RECRUITER`, `ADMIN` | Ownership-checked PDF download (`ADMIN`, owning `STUDENT`, or `RECRUITER` with an application to their job) with `X-Content-Type-Options: nosniff`. |

---

## 3. Recruiter & Company Portal (`/api/recruiters`, `/api/companies`)

| Method | Endpoint | Access | Description |
|---|---|---|---|
| `GET` | `/api/recruiters/dashboard` | `RECRUITER` | Recruiter dashboard readiness endpoint. |
| `POST` | `/api/recruiters/jobs` | `RECRUITER` | Create job under an owned company (`ACTIVE`, `CLOSED`, `DRAFT`). |
| `GET` | `/api/recruiters/jobs` | `RECRUITER` | List paginated jobs owned by authenticated recruiter. |
| `GET` | `/api/recruiters/jobs/{jobId}` | `RECRUITER` | Retrieve owned job details. |
| `PUT` | `/api/recruiters/jobs/{jobId}` | `RECRUITER` | Update owned job listing. |
| `DELETE` | `/api/recruiters/jobs/{jobId}` | `RECRUITER` | Delete owned job listing. |
| `GET` | `/api/recruiters/applications` | `RECRUITER` | List paginated applications across recruiter's jobs (`jobId`, `status` filters). |
| `PATCH` | `/api/recruiters/applications/{applicationId}/status` | `RECRUITER` | Update applicant status (`PENDING`, `SHORTLISTED`, `SELECTED`, `REJECTED`) for owned job. |
| `GET` | `/api/recruiters/candidates/{studentId}` | `RECRUITER` | Ownership-checked candidate profile/application view for applicants to recruiter's jobs. |
| `POST` | `/api/recruiters/companies` | `RECRUITER`, `ADMIN` | Create company owned by authenticated user. |
| `GET` | `/api/recruiters/companies` | `RECRUITER`, `ADMIN` | List owned companies (all for `ADMIN`). |
| `GET` | `/api/recruiters/companies/me` | `RECRUITER`, `ADMIN` | Fetch recruiter's primary company (`404` if none). |
| `GET` | `/api/recruiters/companies/{id}` | `RECRUITER`, `ADMIN` | Get owned company by ID. |
| `PUT` | `/api/recruiters/companies/{id}` | `RECRUITER`, `ADMIN` | Update owned company. |
| `DELETE` | `/api/recruiters/companies/{id}` | `RECRUITER`, `ADMIN` | Delete owned company. |
| `GET` | `/api/companies` | `STUDENT`, `RECRUITER`, `ADMIN` | List companies for job search & dropdowns. |

---

## 4. Admin Portal & Operations (`/api/admin`, `/actuator`)

| Method | Endpoint | Access | Description |
|---|---|---|---|
| `GET` | `/api/admin/dashboard` | `ADMIN` | Aggregated platform counters (users, recruiters, students, companies, jobs, applications). |
| `GET` | `/api/admin/users` | `ADMIN` | List all registered users (`AdminUserDTO`). |
| `PATCH` | `/api/admin/users/{id}/status` | `ADMIN` | Enable or disable user account without altering role. |
| `GET` | `/api/admin/companies` | `ADMIN` | List all companies with associated job counts. |
| `GET` | `/api/admin/analytics` | `ADMIN` | Aggregated placement analytics (monthly application trends, job status & work-mode breakdowns). |
| `GET` | `/api/admin/reports` | `ADMIN` | Placement report dataset with top companies and top jobs. |
| `GET` | `/api/admin/audit-logs` | `ADMIN` | Platform audit trail entries. |
| `GET` | `/actuator/health` | Public | Readiness/liveness health probe (returns HTTP `200`). All other `/actuator/**` endpoints require `ADMIN`. |
