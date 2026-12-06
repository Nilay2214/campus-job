# Indian `+91` SMS Provider & TRAI DLT Compliance Guide

This document compares practical SMS OTP providers for India (`+91` default routing in **CampusJobs**) and outlines the manual steps required when the project owner decides to activate live paid SMS delivery after academic evaluation.

> **Current Production Safety Posture:** Paid SMS delivery is **intentionally disabled** in production (`SmsManagerService` fails closed with HTTP `503` whenever `TWILIO_ACCOUNT_SID` / `TWILIO_AUTH_TOKEN` / `TWILIO_FROM_NUMBER` or `OTP_HASH_SECRET` are absent). Zero paid SMS calls are triggered during tests or normal operation.

---

## 1. Indian `+91` SMS OTP Provider Comparison

| Criteria | Twilio | MSG91 | Fast2SMS | AWS SNS |
|---|---|---|---|---|
| **Global / India Focus** | Global enterprise CPaaS | India-first transactional & OTP specialist | India-first lightweight SMS API | Cloud infrastructure pub/sub + SMS |
| **Indian `+91` Per-SMS Cost** | Higher (~₹4.5–₹6+ INR equivalent per India transactional SMS) | Competitive (~₹0.18–₹0.30 INR depending on DLT volume slab) | Low entry (~₹0.20–₹0.35 INR on DLT / Quick OTP plans) | Pay-as-you-go (~₹0.25–₹0.50 INR + AWS account taxes) |
| **TRAI DLT Requirement (India)** | **Mandatory** for commercial `+91` templates/headers (except limited international/test sandbox) | **Mandatory** DLT PE ID + Header + Template ID mapping built into dashboard | **Mandatory** for DLT Route (`dlt_manual`), optional higher-cost Quick SMS/OTP route | **Mandatory** DLT Entity ID & Template ID headers (`AWS.MM.SMS.EntityId`, `TemplateId`) |
| **Dedicated OTP Helper API** | Verify API or Programmable Messaging REST | SendOTP Flow / Widget + Voice fallback | OTP / DLT REST v2 JSON API | Direct `Publish` API (raw SMS or Cognito SNS) |
| **Spring Boot Integration Complexity** | Very Low (already implemented in `TwilioSmsService.java`) | Low (REST `RestClient` / `WebClient` via `SmsService` interface) | Low (REST POST with `authorization` header) | Medium (`software.amazon.awssdk:sns`) |
| **Webhook / Delivery Receipts (DLR)** | Built-in status callbacks (`queued`, `sent`, `delivered`, `undelivered`) | Native webhook DLR callbacks with DLT error codes | DLR pull / webhook callbacks | CloudWatch Logs + delivery status topic |
| **Recommended Use Case** | Academic demo & international multi-region deployment | Best cost/reliability for production Indian college placement rollouts | Quickest Indian startup prototype with low wallet minimum | Best if backend already runs inside AWS IAM/VPC |

---

## 2. TRAI DLT Regulatory Requirements for Indian `+91` Traffic

In India, commercial and transactional application-to-person (A2P) SMS traffic is regulated by the Telecom Regulatory Authority of India (**TRAI**) under **TCCCPR 2018**:

1. **Principal Entity (PE) Registration:** Register institution/organization entity on an operator DLT portal (Jio TrueConnect, Airtel DLT, Vodafone Idea VILPower, or BSNL/Tata DLT).
2. **Sender ID (Header) Registration:** Register a 6-character alphabetic transactional header (e.g., `CMPJOB`) linked to the PE ID.
3. **Content Template Approval:** Pre-register the exact OTP message pattern with variable placeholder `{#var#}`:
   > `Your Campus Job verification code is {#var#}. Valid for {#var#} minutes.`
4. **Template Scrubber Matching:** Telecom operators reject SMS messages whose body deviates even slightly from the approved DLT template. Notice how `OtpDispatchCoordinator` formats the exact message `"Your Campus Job verification code is " + otpString + ". Valid for " + policy.otpTtlMinutes() + " minutes."` cleanly with fixed phrasing so DLT template matching succeeds reliably.

---

## 3. Architectural Readiness Already Built in CampusJobs

The backend already isolates provider-specific transport behind `SmsService` (`SmsManagerService` -> `TwilioSmsService` / `MockSmsService`):

- **Normalization & Allowlist:** `AuthService.normalizePhoneNumber()` converts formatted Indian numbers (`+91 9876543210`, `98765-43210`, `(+91) 98765-43210`, `9876543210`) into canonical E.164 (`+919876543210`), enforces Indian mobile starting digit `[6-9]`, rejects malformed numbers, and validates `app.sms.allowed-country-codes=+91`.
- **Fail-Closed Crypto Secrets:** `EnvConfigValidator` verifies `OTP_HASH_SECRET` and `SMS_ENCRYPTION_KEY` (when separate) at startup if real SMS credentials are enabled in `prod`.
- **Cross-Instance Phone Lock:** `PhoneOtpLockRepository` acquires `SELECT ... FOR UPDATE` on `phone_otp_locks` before generating tokens or reserving quota.
- **Global Daily Spend Guard:** `SmsDailyUsageRepository.incrementIfBelowLimit(quotaDate, dailyLimit)` caps aggregate daily spend across all Render replicas using UTC calendar dates (`app.sms.daily-limit`, `> 0`).
- **AES-256-GCM Encrypted Transactional Outbox:** `SmsOutboxMessage` stores encrypted OTP message payloads cleanly and releases all DB transactions/connections **before** calling Twilio HTTPS endpoints (`OtpDispatchCoordinator`).
- **Ambiguous Timeout Safety:** Network timeouts (`ResourceAccessException`) return `SmsDeliveryStatus.AMBIGUOUS`, preserving the valid OTP token and keeping daily quota deducted rather than blindly retrying and double-charging.

---

## 4. Manual Activation Checklist (Do Not Execute Until Ready for Paid SMS)

When ready to enable live SMS OTP on Render:

1. Complete KYC & TRAI DLT registration (or verified provider sender setup) with Twilio (or implement an `SmsService` bean for MSG91/AWS SNS).
2. Generate two independent cryptographically random secrets locally (never commit to Git):
   - `OTP_HASH_SECRET`: 32+ random bytes (e.g. `openssl rand -base64 48`)
   - `SMS_ENCRYPTION_KEY`: 32-byte AES key (optional dedicated override; otherwise derived cleanly from server encryption config)
3. Set Render environment variables on the backend service:
   - `OTP_HASH_SECRET=<random-secret>`
   - `TWILIO_ACCOUNT_SID=<sid>`
   - `TWILIO_AUTH_TOKEN=<token>`
   - `TWILIO_FROM_NUMBER=<E.164-sender-or-alphanumeric>`
   - `APP_SMS_DAILY_LIMIT=100` (start conservative and monitor `sms_daily_usage`)
   - `APP_SMS_ALLOWED_COUNTRIES=+91`
4. Restart Render and confirm startup logs pass `EnvConfigValidator` checks cleanly without errors.
5. Test with a single controlled `+91` phone number via **Student Profile -> Link Mobile Number** (`LINK_PHONE`) first to verify end-to-end delivery receipt and quota counter increment.
