<div align="center">

# CampusJobs

**Full-stack campus placement and recruitment SaaS platform connecting students, recruiters, and administrators.**

![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.5-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-18.3-61DAFB?logo=react&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white)
![JWT](https://img.shields.io/badge/JWT-Auth-000000?logo=jsonwebtokens&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Ready-2496ED?logo=docker&logoColor=white)
![Tests](https://img.shields.io/badge/Backend%20Tests-240%20Passing-16A34A)

</div>

---

## Table of Contents

- [Overview](#overview)
- [Portal Features](#portal-features)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Folder Structure](#folder-structure)
- [Database](#database)
- [Installation](#installation)
- [Environment Variables](#environment-variables)
- [Local Execution](#local-execution)
- [Docker Setup](#docker-setup)
- [Testing & Verification](#testing--verification)
- [Deployment](#deployment)
- [Screenshots](#screenshots)

---

## Overview

**CampusJobs** is a role-based web application that manages end-to-end college placement and hiring workflows across three dedicated portals:

- **Student Portal** — profile completion, validated PDF resume management, searchable job discovery, one-click job applications, and real-time status tracking.
- **Recruiter Portal** — company branding management, job creation/editing/lifecycle control, applicant pipeline filtering and status transitions, candidate detail inspection, and authorized resume downloads.
- **Admin Portal** — platform-wide KPI oversight, user activation/deactivation with admin lockout guards, employer oversight, interactive Recharts placement analytics, summary CSV reports, and searchable audit logs.

The Spring Boot backend enforces stateless JWT authentication, `tokenVersion` revocation, `@PreAuthorize` + URL-level RBAC, rate limiting, and fail-fast production configuration validation (`EnvConfigValidator`).

---

## Portal Features

### Authentication & Access Control
- Email/password registration and login (`STUDENT` / `RECRUITER` selectable on registration; self-registered `ADMIN` prohibited).
- Google Sign-In via Firebase ID token verification (`/api/auth/firebase`), Mobile OTP authentication, and token-based forgot/reset password workflows.
- Stateless HMAC-SHA JWT tokens with `tokenVersion` checks, account `enabled` verification, and unified `401` / `403` handling.
- Client-side route role guards (`RequireAuth`, `RequireRole`) and automatic logout upon session expiry.

### Student Portal
- **Student Dashboard (`/dashboard`):** Live application metrics (`Available Jobs`, `Applied Jobs`, `Shortlisted`, `Selected`), profile completion meter, recent applications, and recommended active opportunities.
- **Job Discovery & Details (`/jobs`, `/jobs/:jobId`):** Keyword search, location, salary range, employment type, work mode, and skill filtering; server-side pagination and whitelisted sorting; full role details with duplicate-application protection and deadline enforcement.
- **Student Profile (`/profile`):** Academic, contact, skill, portfolio/LinkedIn/GitHub URL validation (`http://`/`https://` only), and bio persistence.
- **Resume Upload (`/profile/resume`):** PDF upload (`<= 5 MB`, `%PDF-` magic-byte verification, UUID storage path), authorized blob viewing, and file deletion.
- **My Applications (`/applications`):** Status tracking across `PENDING`, `SHORTLISTED`, `SELECTED`, and `REJECTED` stages, plus withdrawal of pending applications.

### Recruiter Portal
- **Recruiter Dashboard (`/recruiter/dashboard`):** Overview KPIs (`Total Jobs Posted`, `Active Jobs`, `Total Applications`, `Shortlisted`), company snapshot, recent job postings, and incoming candidate activity.
- **Manage, Post & Edit Jobs (`/recruiter/jobs`, `/recruiter/jobs/new`, `/recruiter/jobs/:jobId/edit`):** Full recruiter-scoped job CRUD, status controls (`ACTIVE`, `CLOSED`, `DRAFT`), and deletion protection when jobs hold existing applications (`409 Conflict`).
- **Applicant Management (`/recruiter/applications`):** Search and status filtering across recruiter-owned jobs with confirmed transitions (`Shortlisted`, `Selected`, `Rejected`).
- **Candidate Details (`/recruiter/candidates/:studentId`):** Student profile view, application history for the recruiter's roles, and authorized candidate PDF resume download (`/api/resumes/student/{studentId}`).
- **Company Profile (`/recruiter/profile`):** Create and edit recruiter-owned company details with safe external URL scheme enforcement.

### Admin Portal
- **Admin Dashboard (`/admin/dashboard`):** Platform metrics across students, recruiters, admins, companies, jobs, applications, and selected placements, paired with Recent Platform Activity and Quick Actions.
- **Manage Users (`/admin/users`):** Search by email/ID, role filter pills (`ALL`, `STUDENT`, `RECRUITER`, `ADMIN`), status filter, sorting, pagination, confirmation modal account toggling, and active-`ADMIN` disable protection.
- **Manage Companies (`/admin/companies`):** Employer directory with search, sorting, job counts, and XSS-safe external website links.
- **Placement Analytics (`/admin/analytics`):** Interactive Recharts visualizations (Monthly Applications & Placements, Applications by Status, User Registration Growth, Jobs by Employment Type) and Top Hiring Companies rankings.
- **Reports (`/admin/reports`):** Executive summary KPIs, 4-stage application funnel breakdown, top jobs/employers tables, and formula-injection-safe CSV summary export.
- **Audit Logs (`/admin/audit-logs`):** Searchable, filterable, sortable, and paginated event log across registrations, jobs, companies, and applications.

---

## Technology Stack

### Backend
- **Java 17** & **Spring Boot 3.2.5**
- **Spring Security 6** & **jjwt** (Stateless JWT + RBAC + Rate Limiting)
- **Spring Data JPA / Hibernate** & **MySQL 8** (`H2` for tests)
- **springdoc-openapi** (Swagger UI enabled in dev, disabled in prod)
- **JUnit 5** & **Mockito** (`240` automated unit, controller, service, security, and validation tests)

### Frontend
- **React 18.3** & **Vite 5.4**
- **Tailwind CSS 3.4**
- **React Router 6**
- **Axios** (centralized request/response interceptors)
- **Lucide React** (icons), **Recharts 3** (analytics charts), **React Toastify** (notifications)
- **Firebase Authentication 12** (Google Sign-In)

### Infrastructure
- **Docker** & **Docker Compose** (MySQL 8, Spring Boot multi-stage container, Nginx)
- **Vercel** (Frontend SPA hosting + security/CSP headers)
- **Render** (Backend Docker service + Persistent Disk resume storage)

---

## System Architecture

```text
┌──────────────────────────────────────────────────────────────────────┐
│                  Frontend SPA (React 18 + Vite)                      │
│     Public Auth  •  Student Portal  •  Recruiter Portal  •  Admin    │
└──────────────────────────────────┬───────────────────────────────────┘
                                   │ HTTPS + Authorization: Bearer <JWT>
┌──────────────────────────────────▼───────────────────────────────────┐
│                Backend REST API (Spring Boot 3.2.5)                  │
│  SecurityConfig + JwtAuthenticationFilter + Rate Limiting (@PreAuth) │
│  Controllers ──▶ Services (Business / File Storage) ──▶ Repositories │
└───────────────────┬───────────────────────────────────────┬──────────┘
                    │                                       │
        ┌───────────▼───────────┐               ┌───────────▼───────────┐
        │       MySQL 8.0       │               │   Resume Storage      │
        │  JPA / Hibernate ORM  │               │  Local / Render Disk  │
        └───────────────────────┘               └───────────────────────┘
```

---

## Folder Structure

```text
campus-job/
├── backend/
│   ├── src/main/java/com/placement/
│   │   ├── config/          # SecurityConfig, JwtUtil, EnvConfigValidator, DataSeeder (dev), AdminBootstrapRunner
│   │   ├── controller/      # Auth, StudentProfile, StudentJob, Application, Recruiter*, ResumeAccess, Company, Admin
│   │   ├── dto/             # Validated request & response DTOs
│   │   ├── entity/          # User, StudentProfile, Company, Job, Application, PasswordResetToken, MobileOtpToken
│   │   ├── exception/       # GlobalExceptionHandler & domain exceptions
│   │   ├── repository/      # Spring Data JPA repositories
│   │   ├── security/        # IP / account rate limiting & proxy helpers
│   │   ├── service/         # Domain services, FileStorageService, ResumeAccessService, MapperService
│   │   ├── specification/   # JobSpecification dynamic filters
│   │   └── validation/      # @SafeHttpUrl & password policy validators
│   ├── src/main/resources/  # application.properties & application-prod.properties
│   ├── src/test/java/       # 240 automated backend tests
│   ├── Dockerfile           # Multi-stage Java 17 build & non-root spring runtime
│   └── pom.xml
├── frontend/
│   ├── src/
│   │   ├── api/             # Axios instance & error/401 interceptors
│   │   ├── components/      # auth/, dashboard/, jobs/, layout/, profile/, recruiter/, ui/
│   │   ├── context/         # AuthContext (JWT expiry check, role & session state)
│   │   ├── pages/           # Home, Auth pages, jobs/, dashboard/, profile/, applications/, recruiter/, admin/
│   │   ├── services/        # Typed REST API service modules
│   │   ├── utils/           # Role dashboard utilities & safe URL/format helpers
│   │   ├── App.jsx          # Route & role guard definitions
│   │   └── firebase.js      # Guarded Firebase initialization (no demo fallback in prod)
│   ├── .env.example
│   ├── .env.production.example
│   ├── vercel.json          # Vercel build, security headers, CSP & SPA rewrites
│   └── vite.config.js
├── docs/                    # API docs, ER diagram, Docker, deployment guides & final-year submission suite
│   └── final-submission/    # 27-section report, Mermaid diagrams, SMS DLT guide & viva prep
├── .env.example             # Root Docker/backend env template (dev placeholders only)
├── .env.production.example  # Full production env template
├── docker-compose.yml       # Local Docker stack
├── docker-compose.prod.yml  # Production Docker Compose stack
└── vercel.json
```

---

## Database

Core relational schema (MySQL 8.0 in runtime, H2 in Maven tests):

| Entity | Table | Description |
|---|---|---|
| `User` | `users` | Auth credentials, role (`STUDENT`, `RECRUITER`, `ADMIN`), `enabled`, `tokenVersion` |
| `StudentProfile` | `student_profiles` | Student contact, academics, skills, social links, `resumeUrl` |
| `Company` | `companies` | Employer profile owned by a recruiter |
| `Job` | `jobs` | Job openings scoped to a company/recruiter (`ACTIVE`, `CLOSED`, `DRAFT`) |
| `Application` | `applications` | Student-job submissions (`PENDING`, `SHORTLISTED`, `SELECTED`, `REJECTED`) |
| `PasswordResetToken` | `password_reset_tokens` | Single-use SHA-256 hashed reset tokens with TTL |
| `EmailVerificationToken` | `email_verification_tokens` | Single-use SHA-256 hashed email verification tokens with 24h TTL |
| `MobileOtpToken` | `mobile_otp_tokens` | Purpose-scoped (`LOGIN` / `LINK_PHONE`) HMAC-SHA256 OTP state, `user_id`, attempt & resend limits |
| `PhoneOtpLock` | `phone_otp_locks` | Per-phone DB pessimistic-lock anchor (`SELECT ... FOR UPDATE`) for cross-instance serialization |
| `SmsDailyUsage` | `sms_daily_usage` | Atomic UTC-day global SMS quota ledger (`usage_date`, `sent_count`) |
| `SmsOutboxMessage` | `sms_outbox_messages` | AES-256-GCM encrypted SMS outbox tracking `PENDING` / `DISPATCHING` / `SENT` / `AMBIGUOUS` / `FAILED` |

- In local development (`dev`), `DataSeeder` (`@Profile("dev")`) seeds demo dev accounts (`admin@placement.com` / `recruiter@placement.com`) and `Acme Corp` only when companies are empty. It never runs in `default` or `prod`.
- Production enforces SSL MySQL (`useSSL=true&requireSSL=true`). After initial schema creation, migrate `DDL_AUTO` from `update` to `validate` with versioned SQL migrations (`Flyway`/`Liquibase`).

---

## Installation

### Prerequisites
- **Java 17+** & **Maven 3.8+**
- **Node.js 18+** & **npm**
- **MySQL 8.0** (or **Docker Desktop**)

```bash
git clone https://github.com/Nilay2214/campus-job.git
cd campus-job
```

---

## Environment Variables

Templates are provided without real secrets:
- [`.env.example`](.env.example) — local development & Docker Compose template (contains development-only placeholders such as `placementpass`; replace before shared use).
- [`.env.production.example`](.env.production.example) — full backend + frontend production reference.
- [`frontend/.env.example`](frontend/.env.example) & [`frontend/.env.production.example`](frontend/.env.production.example) — Vite/Vercel frontend templates.

Actual `.env`, `.env.local`, `.env.production`, `frontend/.env`, and `backend/.env` files are excluded via `.gitignore` and must never be committed.

---

## Local Execution

### 1. Backend (Spring Boot on `:8080`)
Create MySQL database `placement_db` and provide required local env vars (`DB_PASSWORD`, etc.):
```bash
cd backend
mvn clean spring-boot:run -Dspring-boot.run.profiles=dev
```
Swagger UI (dev only): `http://localhost:8080/swagger-ui/index.html`

### 2. Frontend (Vite on `:3000`)
```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```
App runs at `http://localhost:3000`.

---

## Docker Setup

```bash
cp .env.example .env
# Edit .env with your local DB password and secret values
docker compose up --build -d
docker compose ps
```
For production containers, configure `.env.production` and run `docker compose -f docker-compose.prod.yml --env-file .env.production up -d`. See [docs/DOCKER.md](docs/DOCKER.md) for full details.

---

## Testing & Verification

### Backend Tests (`332` Tests Passing)
```bash
mvn clean test -f backend/pom.xml
```
Verified **332 tests, 0 failures, 0 errors, 0 skipped** across unit, controller (`MockMvc`), DTO validation, JWT/security config, mandatory phone onboarding, authenticated phone linking, persistent daily SMS quota, DB phone locking, encrypted transactional outbox, TiDB concurrency integration, Brevo SMTP async email flows, and production config suites.

### Frontend Unit Tests & Production Build
```bash
node --test frontend/src/utils/authValidation.test.mjs
npm --prefix frontend run build
```
Verified **3/3 utility tests passing** (`authValidation.test.mjs`) and clean Vite production bundle generation (`vite build`).

---

## Deployment

- **Backend (Render via `backend/Dockerfile`):**
  - Set `SPRING_PROFILES_ACTIVE=prod` (mandatory — activates `EnvConfigValidator` fail-fast production checks and disables Swagger UI / SQL logs).
  - Attach a Render Persistent Disk at `/var/data/uploads` and set `RESUME_DIR=/var/data/uploads/resumes` for durable PDF storage under non-root user `spring`.
  - Configure strong `JWT_SECRET` (`>= 32` UTF-8 bytes), managed MySQL SSL credentials, `FIREBASE_PROJECT_ID`, and exact HTTPS `CORS_ALLOWED_ORIGINS` / `APP_FRONTEND_URL`.
  - Use opt-in `ADMIN_BOOTSTRAP_ENABLED=true` with strong `ADMIN_EMAIL` / `ADMIN_PASSWORD` only on initial setup, then immediately set it back to `false`.
- **Frontend (Vercel via `frontend/vercel.json`):**
  - Set Vercel Project **Root Directory** to `frontend`.
  - Configure all `VITE_API_BASE_URL` and `VITE_FIREBASE_*` environment variables in Vercel Production settings and authorize your Vercel domain in Firebase Console.

---

## Final-Year Submission Documentation

Complete academic and engineering documentation is available under [`docs/final-submission/`](docs/final-submission/):
- [27-Section Final-Year Engineering Project Report](docs/final-submission/FINAL_PROJECT_REPORT.md)
- [System Architecture, ER, DFD & Sequence Diagrams](docs/final-submission/SYSTEM_DIAGRAMS.md)
- [Indian `+91` SMS Provider & TRAI DLT Activation Guide](docs/final-submission/INDIAN_SMS_DLT_AND_ACTIVATION_GUIDE.md)
- [Live Demo Checklist (10–15 Min) & 34 Viva Q&As](docs/final-submission/DEMO_AND_VIVA_GUIDE.md)

---

## Live Cloud Deployment

- **Frontend (Vercel):** https://campus-job-amber.vercel.app
- **Backend API & Actuator Health (Render):** https://campus-job-veqq.onrender.com/actuator/health

---

## License

MIT License — see project repository details for usage terms.
