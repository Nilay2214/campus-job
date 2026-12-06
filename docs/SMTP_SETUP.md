# CampusJobs Production SMTP Email Setup Guide (Render)

CampusJobs uses Spring Boot `JavaMailSender` with provider-independent SMTP configuration driven entirely by environment variables. No credentials or provider-specific code are hardcoded.

---

## Required & Optional Environment Variables

| Variable | Required in Prod | Default | Description |
| :--- | :--- | :--- | :--- |
| `MAIL_HOST` | Yes (for real delivery) | `""` | SMTP server hostname (e.g. `smtp-relay.brevo.com`, `smtp.sendgrid.net`, `smtp.gmail.com`) |
| `MAIL_PORT` | Yes (for real delivery) | `587` | SMTP port (`587` recommended for STARTTLS) |
| `MAIL_USERNAME` | Yes (when `MAIL_SMTP_AUTH=true`) | `""` | SMTP login username / API username |
| `MAIL_PASSWORD` | Yes (when `MAIL_SMTP_AUTH=true`) | `""` | SMTP password / App Password / provider API key (treat as secret) |
| `MAIL_FROM` | Recommended | `noreply@campusjob.com` | Verified sender address shown to recipients |
| `MAIL_SMTP_AUTH` | Recommended | `true` | Enables SMTP authentication |
| `MAIL_SMTP_STARTTLS_ENABLE` | Recommended | `true` | Enables STARTTLS encryption upgrade on port `587` |
| `MAIL_SMTP_STARTTLS_REQUIRED` | Optional | `true` (`prod`) / `false` (default) | Enforces TLS handshake in production |
| `MAIL_ENABLED` | Optional | `true` | Set `false` to explicitly disable outbound mail without removing config |
| `MAIL_REQUIRED` | Optional | `false` | Set `true` to fail startup if `MAIL_HOST`, `MAIL_USERNAME`, or `MAIL_PASSWORD` is missing |

> **Note on `EnvConfigValidator`:** If either `MAIL_USERNAME` or `MAIL_PASSWORD` is set without the other, startup validation intentionally fails to catch partial credential configuration early.

---

## Provider Examples (STARTTLS on Port `587`)

- **Brevo (Sendinblue):** `MAIL_HOST=smtp-relay.brevo.com`, `MAIL_PORT=587`, verified sender in `MAIL_FROM`
- **SendGrid:** `MAIL_HOST=smtp.sendgrid.net`, `MAIL_PORT=587`, `MAIL_USERNAME=apikey`, `MAIL_PASSWORD=<your-sendgrid-api-key>`
- **Postmark / Resend / Mailgun:** Use provider SMTP host + port `587` + provider SMTP credentials + verified domain in `MAIL_FROM`
- **Gmail (testing / low volume):** `MAIL_HOST=smtp.gmail.com`, `MAIL_PORT=587`, `MAIL_USERNAME=<gmail-address>`, `MAIL_PASSWORD=<16-char Google App Password>`

---

## Configuring SMTP in Render

1. Open your Render Dashboard → select the **campus-job** backend service (`srv-dbeqib2vcj2c73dqnh0g`).
2. Go to **Environment** in the left navigation.
3. Add or update the environment variables above (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_SMTP_AUTH=true`, `MAIL_SMTP_STARTTLS_ENABLE=true`).
4. Never commit `MAIL_PASSWORD` or paste it into code or logs; mark sensitive values as secret in Render.
5. Recommended first rollout: keep `MAIL_REQUIRED=false` until a test password-reset email succeeds, then optionally set `MAIL_REQUIRED=true` to enforce SMTP readiness on boot.
6. Click **Save, rebuild, and deploy** (or **Save changes** followed by a manual deploy) when you are ready to activate the updated environment.

---

## Development Behavior

- When `MAIL_HOST` and credentials are omitted locally (and `SPRING_PROFILES_ACTIVE` is not `prod`), `EmailService` enters **SIMULATION mode**: emails are not dispatched over the network and reset links/tokens are suppressed from logs.
- When `SPRING_PROFILES_ACTIVE=prod` and SMTP is unconfigured (or fails during critical password reset dispatch), password reset requests fail cleanly with HTTP `503 Service Unavailable` (`ServiceUnavailableException`) before revealing user existence.
