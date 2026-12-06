# CampusJobs — System Architecture, ER, DFD & Sequence Diagrams

This document contains visual engineering diagrams (Mermaid + ASCII) representing the production **CampusJobs** platform (`Nilay2214/campus-job`).

---

## 1. High-Level Cloud & Production Architecture

```mermaid
flowchart TB
    User["Students, Recruiters & Admins (Desktop / Mobile Browser)"]
    Vercel["Vercel Edge CDN — React 18 + Vite SPA (campus-job-amber.vercel.app)"]
    Firebase["Firebase Authentication (Google OAuth2 / OIDC Identity)"]
    Render["Render Web Service — Spring Boot 3.2.5 / Java 17 (campus-job-veqq.onrender.com)"]
    Disk["Render Persistent Disk (/var/data/uploads/resumes PDFs)"]
    TiDB["TiDB Cloud Serverless (MySQL 8 Dialect + TLS / UTC)"]
    Brevo["Brevo SMTP Relay (TLS Email Verification, Welcome & Reset)"]
    Outbox["Decoupled SMS Outbox Coordinator (OTP + AES-256-GCM + Quota Ledger)"]
    Twilio["External SMS Gateway (Twilio — Disabled by Default in Free Mode)"]

    User -->|"HTTPS + CSP / HSTS"| Vercel
    User -->|"Google Sign-In Popup"| Firebase
    Vercel -->|"REST API (HTTPS + JWT Bearer)"| Render
    Render -->|"Verify Firebase ID Token"| Firebase
    Render -->|"HikariCP + JDBC (SSL)"| TiDB
    Render -->|"UUID PDF I/O"| Disk
    Render -->|"Async Mail Events"| Brevo
    Render -->|"REQUIRES_NEW Short Tx"| Outbox
    Outbox -.->|"Out-of-Tx HTTPS (When Enabled)"| Twilio
```

---

## 2. Database Entity-Relationship (ER) Diagram

```mermaid
erDiagram
    USERS {
        bigint id PK
        varchar email UK
        varchar password
        varchar full_name
        varchar phone_number UK "Verified phone only"
        varchar pending_phone_number "Unverified registration/onboarding claim"
        boolean phone_verified
        boolean onboarding_completed "NULL=legacy ok, FALSE=pending, TRUE=done"
        varchar auth_provider
        enum role "STUDENT, RECRUITER, ADMIN"
        boolean enabled
        int token_version
        datetime created_at
    }

    STUDENT_PROFILES {
        bigint id PK
        bigint user_id FK,UK
        varchar full_name
        varchar phone
        varchar department
        varchar branch
        varchar cgpa
        varchar graduation_year
        text skills
        text bio
        varchar linkedin_url
        varchar github_url
        varchar portfolio_url
        varchar resume_url
    }

    COMPANIES {
        bigint id PK
        varchar name
        varchar industry
        varchar website
        varchar location
        text description
        varchar logo
        bigint recruiter_user_id FK
        datetime created_at
        datetime updated_at
    }

    JOBS {
        bigint id PK
        varchar title
        text description
        text eligibility
        text required_skills
        varchar location
        decimal salary_min
        decimal salary_max
        varchar employment_type
        varchar work_mode
        varchar experience
        datetime deadline
        varchar status "ACTIVE, CLOSED, DRAFT"
        bigint company_id FK
        bigint recruiter_user_id FK
        datetime created_at
        datetime updated_at
    }

    APPLICATIONS {
        bigint id PK
        bigint student_id FK
        bigint job_id FK
        varchar status "PENDING, SHORTLISTED, SELECTED, REJECTED"
        datetime applied_at
    }

    EMAIL_VERIFICATION_TOKENS {
        bigint id PK
        varchar token_hash UK
        bigint user_id FK
        datetime expiry
        boolean used
        datetime created_at
    }

    PASSWORD_RESET_TOKENS {
        bigint id PK
        varchar token_hash UK
        bigint user_id FK
        datetime expiry
        boolean used
        datetime created_at
    }

    MOBILE_OTP_TOKENS {
        bigint id PK
        varchar phone_number
        bigint user_id "Bound user for LINK_PHONE"
        varchar purpose "LOGIN or LINK_PHONE"
        varchar otp_hash "HMAC-SHA256 hex"
        datetime expiry
        int attempts
        int resend_count
        boolean used
        datetime created_at
    }

    PHONE_OTP_LOCKS {
        varchar phone_number PK
    }

    SMS_DAILY_USAGE {
        date usage_date PK "UTC Billing Date"
        int sent_count
    }

    SMS_OUTBOX_MESSAGES {
        bigint id PK
        varchar phone_number
        varchar encrypted_payload "AES-256-GCM Ciphertext"
        varchar status "PENDING, DISPATCHING, SENT, FAILED, AMBIGUOUS"
        int attempt_count
        date usage_quota_date
        bigint otp_token_id
        varchar last_error
        datetime created_at
        datetime updated_at
        datetime sent_at
    }

    USERS ||--o| STUDENT_PROFILES : "owns 1-to-1 profile"
    USERS ||--o{ COMPANIES : "recruiter owns"
    COMPANIES ||--o{ JOBS : "publishes"
    USERS ||--o{ JOBS : "recruiter manages"
    STUDENT_PROFILES ||--o{ APPLICATIONS : "submits"
    JOBS ||--o{ APPLICATIONS : "receives"
    USERS ||--o{ EMAIL_VERIFICATION_TOKENS : "verifies email"
    USERS ||--o{ PASSWORD_RESET_TOKENS : "resets password"
    USERS ||--o{ MOBILE_OTP_TOKENS : "links phone"
    PHONE_OTP_LOCKS ||--o{ MOBILE_OTP_TOKENS : "serializes OTP issue"
    SMS_DAILY_USAGE ||--o{ SMS_OUTBOX_MESSAGES : "tracks UTC quota"
    MOBILE_OTP_TOKENS ||--o| SMS_OUTBOX_MESSAGES : "dispatched via"
```

---

## 3. Data Flow Diagrams (DFD)

### Level 0 — Context Diagram

```mermaid
flowchart LR
    Student["Student"] -->|"Register, Verify, Profile, Resume, Apply"| System(("CampusJobs Platform"))
    Recruiter["Recruiter"] -->|"Company Profile, Job Postings, Shortlist / Select"| System
    Admin["Administrator"] -->|"User Activation, Analytics, Reports, Audit Logs"| System
    System -->|"Placement Alerts, Resumes, Status Updates"| Student
    System -->|"Candidate Applications, PDF Resumes"| Recruiter
    System -->|"Platform Metrics, Audit Trail"| Admin
    System <-->|"OAuth / SMTP / SMS Gateway"| External["External Services (Firebase, Brevo SMTP, SMS Provider)"]
```

### Level 1 — Core Subsystems & Data Stores

```mermaid
flowchart TB
    Actor["Authenticated / Public User"]
    P1["1.0 Identity, Onboarding & Security Gateway"]
    P2["2.0 Student Profile & Resume Storage"]
    P3["3.0 Job Discovery & Application Workflow"]
    P4["4.0 Recruiter Hiring Pipeline"]
    P5["5.0 Admin Governance & Analytics"]

    D1[("D1: users & tokens")]
    D2[("D2: student_profiles & /uploads/resumes")]
    D3[("D3: companies & jobs")]
    D4[("D4: applications")]

    Actor --> P1
    P1 <--> D1
    P1 -->|"JWT + Role + Onboarding Gate"| P2
    P1 -->|"JWT + Role + Onboarding Gate"| P3
    P1 -->|"JWT + RECRUITER Role"| P4
    P1 -->|"JWT + ADMIN Role"| P5

    P2 <--> D2
    P3 <--> D3
    P3 <--> D4
    P4 <--> D3
    P4 <--> D4
    P5 --> D1
    P5 --> D3
    P5 --> D4
```

### Level 2 — Mobile OTP & Decoupled Encrypted SMS Outbox Pipeline

```mermaid
flowchart LR
    Req["POST /api/auth/mobile/request-otp or /account/phone/request-otp"] --> Norm["Normalize Phone (+91 E.164 & Allowlist)"]
    Norm --> PreCheck["Preflight: SMS Enabled & OTP Secret Check (Fail Closed 503)"]
    PreCheck --> Tx1["Tx 1 (REQUIRES_NEW): Lock phone_otp_locks FOR UPDATE"]
    Tx1 --> Limits["Check Cooldown, Hourly Cap & Resend Limit"]
    Limits --> Quota["Atomic Increment sms_daily_usage WHERE sent_count < limit"]
    Quota --> Save["Save HMAC-SHA256 MobileOtpToken + AES-256-GCM SmsOutboxMessage"]
    Save --> Tx2["Tx 2 (REQUIRES_NEW): Claim Outbox PENDING -> DISPATCHING & Decrypt"]
    Tx2 --> Http["Out-of-Tx Provider Dispatch (Twilio / Mock)"]
    Http -->|"SENT"| Tx3A["Tx 3A: Outbox = SENT, Keep Token & Quota"]
    Http -->|"AMBIGUOUS (Timeout)"| Tx3B["Tx 3B: Outbox = AMBIGUOUS, Keep Token & Quota (No Retry Refund)"]
    Http -->|"FAILED (Pre-send Rejection)"| Tx3C["Tx 3C: Outbox = FAILED, Delete Unused Token & Refund Quota"]
```

---

## 4. Key Engineering Sequence Diagrams

### 4.1 Mandatory Phone Onboarding Gate (Google OAuth + First-Time Access)

```mermaid
sequenceDiagram
    actor U as New Google User
    participant FE as React App
    participant API as AuthController / Interceptor
    participant DB as TiDB (users)

    U->>FE: Click Continue with Google
    FE->>API: POST /api/auth/firebase (idToken)
    API->>DB: Create User (onboardingCompleted=false, authProvider=GOOGLE)
    API-->>FE: 200 AuthResponse (phoneOnboardingRequired=true)
    FE->>FE: Redirect to /onboarding/mobile
    opt Bypasses UI & Calls Protected API Directly
        FE->>API: GET /api/students/profile
        API->>API: OnboardingInterceptor checks AppUserDetails
        API-->>FE: 403 Forbidden (code: PHONE_ONBOARDING_REQUIRED)
    end
    U->>FE: Submit Valid +91 Mobile Number
    FE->>API: POST /api/auth/onboarding/mobile
    API->>DB: Set pendingPhoneNumber=+91..., onboardingCompleted=true
    API-->>FE: 200 AuthResponse (phoneOnboardingRequired=false)
    FE->>API: GET /api/students/profile
    API-->>FE: 200 StudentProfileDTO
```

### 4.2 TiDB Repeatable-Read Current-Read Student Profile Initialization

```mermaid
sequenceDiagram
    actor T1 as Thread A
    actor T2 as Thread B
    participant Init as StudentProfileInitializer
    participant DB as TiDB Cloud (REPEATABLE READ)

    Note over Init,DB: Concurrency fix commits 222f388 & 5a22849
    T1->>Init: getOrCreateProfile(userId)
    T2->>Init: getOrCreateProfile(userId)
    T1->>DB: REQUIRES_NEW: SELECT user FOR UPDATE (acquires row lock)
    T2->>DB: REQUIRES_NEW: SELECT user FOR UPDATE (waits on lock)
    T1->>DB: findByUserIdForUpdate(userId) -> empty
    T1->>DB: INSERT student_profiles & COMMIT
    Note over DB: Lock released; T2 wakes up
    T2->>DB: findByUserIdForUpdate(userId) -> Current Read sees T1 committed row!
    T2-->>Init: Returns existing StudentProfile (Zero duplicate inserts / 1062 errors)
```
