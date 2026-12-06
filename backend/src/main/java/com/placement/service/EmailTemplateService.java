package com.placement.service;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.net.URI;

/**
 * Generates responsive CampusJobs plain-text and HTML email templates.
 * All user-supplied values and URLs are escaped or validated before HTML interpolation.
 */
@Service
public class EmailTemplateService {

    public record EmailContent(
            String templateName,
            String subject,
            String plainTextBody,
            String htmlBody
    ) {}

    public EmailContent passwordReset(String resetLink, int expirationMinutes) {
        String safeUrl = sanitizeHttpUrl(resetLink);
        String subject = "Campus Job — Password Reset Request";
        int ttl = Math.max(1, expirationMinutes);

        String plainText = "Hello,\n\n"
                + "We received a request to reset your Campus Job password.\n\n"
                + "You can reset your password by clicking the link below or pasting it into your browser:\n"
                + (resetLink == null ? "" : resetLink.trim()) + "\n\n"
                + "This link expires in " + ttl + " minutes and can only be used once.\n\n"
                + "If you did not request this password reset, you can safely ignore this email.\n\n"
                + "Regards,\n"
                + "Campus Job Team\n";

        String bodyHtml = "<p style=\"margin:0 0 16px 0;\">Hello,</p>"
                + "<p style=\"margin:0 0 16px 0;\">We received a request to reset the password for your CampusJobs account.</p>"
                + actionButtonHtml(safeUrl, "Reset Password")
                + "<p style=\"margin:16px 0;font-size:13px;color:#64748B;\">This link expires in <strong>"
                + ttl
                + " minutes</strong> and can only be used once. If the button above does not work, copy and paste this URL into your browser:</p>"
                + (!safeUrl.isEmpty()
                    ? "<p style=\"margin:0 0 16px 0;word-break:break-all;font-size:12px;color:#2563EB;\">"
                        + escapeHtml(safeUrl) + "</p>"
                    : "")
                + "<p style=\"margin:0;color:#64748B;font-size:13px;\">If you did not request a password reset, no action is needed.</p>";

        return new EmailContent(
                "password-reset",
                subject,
                plainText,
                wrapLayout("Password Reset Request", bodyHtml)
        );
    }

    public EmailContent welcome(String fullName, String roleLabel, String loginUrl) {
        String displayName = fallbackText(fullName, "there");
        String roleText = fallbackText(roleLabel, "Member");
        String safeUrl = sanitizeHttpUrl(loginUrl);
        String subject = "Welcome to CampusJobs";

        String plainText = "Hello " + displayName + ",\n\n"
                + "Welcome to CampusJobs! Your " + roleText + " account has been created.\n\n"
                + (safeUrl.isEmpty() ? "" : "Sign in to explore opportunities:\n" + safeUrl + "\n\n")
                + "Regards,\nCampusJobs Team\n";

        String bodyHtml = "<p style=\"margin:0 0 16px 0;\">Hello " + escapeHtml(displayName) + ",</p>"
                + "<p style=\"margin:0 0 16px 0;\">Welcome to <strong>CampusJobs</strong>! Your "
                + escapeHtml(roleText) + " account is ready.</p>"
                + (!safeUrl.isEmpty() ? actionButtonHtml(safeUrl, "Open CampusJobs") : "")
                + "<p style=\"margin:16px 0 0 0;font-size:13px;color:#64748B;\">Complete your profile to get the most out of campus placement drives.</p>";

        return new EmailContent(
                "welcome",
                subject,
                plainText,
                wrapLayout("Welcome to CampusJobs", bodyHtml)
        );
    }

    /**
     * Email verification template (prepared for future verification workflow).
     */
    public EmailContent emailVerification(String fullName, String verificationLink, int expirationMinutes) {
        String displayName = fallbackText(fullName, "there");
        String safeUrl = sanitizeHttpUrl(verificationLink);
        int ttl = Math.max(1, expirationMinutes);
        String subject = "Verify Your CampusJobs Email Address";

        String plainText = "Hello " + displayName + ",\n\n"
                + "Please verify your email address to activate all CampusJobs features:\n"
                + (verificationLink == null ? "" : verificationLink.trim()) + "\n\n"
                + "This verification link expires in " + ttl + " minutes.\n\n"
                + "Regards,\nCampusJobs Team\n";

        String bodyHtml = "<p style=\"margin:0 0 16px 0;\">Hello " + escapeHtml(displayName) + ",</p>"
                + "<p style=\"margin:0 0 16px 0;\">Please verify your email address to finish securing your CampusJobs account.</p>"
                + actionButtonHtml(safeUrl, "Verify Email Address")
                + "<p style=\"margin:16px 0;font-size:13px;color:#64748B;\">This link expires in <strong>"
                + ttl + " minutes</strong>.</p>"
                + (!safeUrl.isEmpty()
                    ? "<p style=\"margin:0;word-break:break-all;font-size:12px;color:#2563EB;\">"
                        + escapeHtml(safeUrl) + "</p>"
                    : "");

        return new EmailContent(
                "email-verification",
                subject,
                plainText,
                wrapLayout("Verify Your Email", bodyHtml)
        );
    }

    public EmailContent applicationSubmitted(
            String studentName,
            String jobTitle,
            String companyName,
            String applicationsUrl
    ) {
        String displayName = fallbackText(studentName, "Candidate");
        String safeJob = fallbackText(jobTitle, "the position");
        String safeCompany = fallbackText(companyName, "the hiring team");
        String safeUrl = sanitizeHttpUrl(applicationsUrl);
        String subject = "Application Submitted: " + sanitizeSubjectText(safeJob);

        String plainText = "Hello " + displayName + ",\n\n"
                + "Your application for " + safeJob + " at " + safeCompany + " has been submitted successfully.\n\n"
                + (safeUrl.isEmpty() ? "" : "Track your application status here:\n" + safeUrl + "\n\n")
                + "Regards,\nCampusJobs Team\n";

        String bodyHtml = "<p style=\"margin:0 0 16px 0;\">Hello " + escapeHtml(displayName) + ",</p>"
                + "<p style=\"margin:0 0 16px 0;\">Your application for <strong>" + escapeHtml(safeJob)
                + "</strong> at <strong>" + escapeHtml(safeCompany) + "</strong> has been received.</p>"
                + (!safeUrl.isEmpty() ? actionButtonHtml(safeUrl, "View My Applications") : "")
                + "<p style=\"margin:16px 0 0 0;font-size:13px;color:#64748B;\">You can check status updates anytime from your CampusJobs dashboard.</p>";

        return new EmailContent(
                "application-submitted",
                subject,
                plainText,
                wrapLayout("Application Received", bodyHtml)
        );
    }

    public EmailContent applicationStatusChanged(
            String studentName,
            String jobTitle,
            String companyName,
            String newStatus,
            String applicationsUrl
    ) {
        String displayName = fallbackText(studentName, "Candidate");
        String safeJob = fallbackText(jobTitle, "your applied role");
        String safeCompany = fallbackText(companyName, "the employer");
        String safeStatus = fallbackText(newStatus, "UPDATED");
        String safeUrl = sanitizeHttpUrl(applicationsUrl);
        String subject = "Application Status Update: " + sanitizeSubjectText(safeJob);

        String plainText = "Hello " + displayName + ",\n\n"
                + "Your application status for " + safeJob + " at " + safeCompany
                + " has been updated to: " + safeStatus + ".\n\n"
                + (safeUrl.isEmpty() ? "" : "View details in CampusJobs:\n" + safeUrl + "\n\n")
                + "Regards,\nCampusJobs Team\n";

        String bodyHtml = "<p style=\"margin:0 0 16px 0;\">Hello " + escapeHtml(displayName) + ",</p>"
                + "<p style=\"margin:0 0 16px 0;\">There is an update on your application for <strong>"
                + escapeHtml(safeJob) + "</strong> at <strong>" + escapeHtml(safeCompany) + "</strong>.</p>"
                + "<div style=\"margin:16px 0;padding:12px 16px;border-radius:8px;background-color:#EFF6FF;border:1px solid #DBEAFE;color:#1E40AF;font-size:14px;\">"
                + "Current Status: <strong>" + escapeHtml(safeStatus) + "</strong></div>"
                + (!safeUrl.isEmpty() ? actionButtonHtml(safeUrl, "View Application Status") : "");

        return new EmailContent(
                "application-status-changed",
                subject,
                plainText,
                wrapLayout("Application Status Updated", bodyHtml)
        );
    }

    public String escapeHtml(String input) {
        return input == null ? "" : HtmlUtils.htmlEscape(input);
    }

    public String sanitizeHttpUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return "";
        }
        String trimmed = rawUrl.trim();
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    && uri.getHost() != null && !uri.getHost().isBlank()) {
                return uri.toASCIIString();
            }
        } catch (IllegalArgumentException ignored) {
            return "";
        }
        return "";
    }

    private String wrapLayout(String heading, String innerContentHtml) {
        return "<!DOCTYPE html>"
                + "<html lang=\"en\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\">"
                + "<title>" + escapeHtml(heading) + "</title></head>"
                + "<body style=\"margin:0;padding:0;background-color:#F8FAFC;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#0F172A;line-height:1.6;\">"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" style=\"background-color:#F8FAFC;padding:24px 12px;\">"
                + "<tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" style=\"max-width:580px;background-color:#FFFFFF;border:1px solid #E2E8F0;border-radius:12px;overflow:hidden;\">"
                + "<tr><td style=\"background-color:#172554;padding:20px 28px;\">"
                + "<span style=\"font-size:18px;font-weight:700;color:#FFFFFF;letter-spacing:-0.01em;\">CampusJobs</span>"
                + "</td></tr>"
                + "<tr><td style=\"padding:28px;\">"
                + "<h1 style=\"margin:0 0 16px 0;font-size:20px;font-weight:700;color:#0F172A;\">" + escapeHtml(heading) + "</h1>"
                + "<div style=\"font-size:14px;color:#334155;\">" + innerContentHtml + "</div>"
                + "</td></tr>"
                + "<tr><td style=\"padding:16px 28px;border-top:1px solid #E2E8F0;background-color:#F8FAFC;font-size:12px;color:#64748B;\">"
                + "CampusJobs Placement Platform &middot; Automated transactional message"
                + "</td></tr>"
                + "</table>"
                + "</td></tr></table></body></html>";
    }

    private String actionButtonHtml(String safeUrl, String label) {
        if (safeUrl == null || safeUrl.isEmpty()) {
            return "";
        }
        return "<p style=\"margin:20px 0;\">"
                + "<a href=\"" + escapeHtml(safeUrl) + "\" "
                + "style=\"display:inline-block;padding:12px 22px;background-color:#2563EB;color:#FFFFFF;text-decoration:none;font-weight:600;font-size:14px;border-radius:8px;\">"
                + escapeHtml(label)
                + "</a></p>";
    }

    private String fallbackText(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private String sanitizeSubjectText(String value) {
        return value.replaceAll("[\\r\\n]+", " ").trim();
    }
}
