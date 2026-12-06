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

        boolean isStudent = "STUDENT".equalsIgnoreCase(roleText) || "ROLE_STUDENT".equalsIgnoreCase(roleText);
        boolean isRecruiter = "RECRUITER".equalsIgnoreCase(roleText) || "ROLE_RECRUITER".equalsIgnoreCase(roleText);

        String subject;
        String introLine;
        String sectionTitle;
        String[] highlights;
        String closingNote;

        if (isStudent) {
            subject = "Welcome to CampusJobs – Your Career Journey Starts Here!";
            introLine = "Welcome to CampusJobs! CampusJobs helps students connect with verified employers, campus placement drives, and early-career opportunities in one place.";
            sectionTitle = "Here is what you can do next:";
            highlights = new String[]{
                    "Discover jobs and internships matched to your skills",
                    "Apply for opportunities with a single streamlined flow",
                    "Track application progress from submission through shortlisting",
                    "Complete your student profile and upload your resume to get noticed by recruiters"
            };
            closingNote = "Complete your student profile and upload your resume so you are ready when new roles open.";
        } else if (isRecruiter) {
            subject = "Welcome to CampusJobs – Start Hiring Talent!";
            introLine = "Welcome to CampusJobs! CampusJobs gives your recruitment team a centralized workspace to reach qualified campus candidates and manage hiring drives.";
            sectionTitle = "Here is how to get started:";
            highlights = new String[]{
                    "Create or complete your company profile for prospective applicants",
                    "Post job opportunities and internships across campus roles",
                    "Review student applications and resumes in one place",
                    "Manage candidates and recruitment activities through each hiring stage"
            };
            closingNote = "Sign in to set up your company profile and publish your first job opening.";
        } else {
            subject = "Welcome to CampusJobs";
            introLine = "Welcome to CampusJobs! Your " + roleText + " account has been created.";
            sectionTitle = "Getting started on CampusJobs:";
            highlights = new String[]{
                    "Complete your profile details",
                    "Explore platform opportunities and workflows"
            };
            closingNote = "Sign in anytime to manage your CampusJobs activity.";
        }

        StringBuilder plainText = new StringBuilder();
        plainText.append("Hello ").append(displayName).append(",\n\n")
                .append(introLine).append("\n\n")
                .append(sectionTitle).append("\n");
        for (String item : highlights) {
            plainText.append("- ").append(item).append("\n");
        }
        plainText.append("\n");
        if (!safeUrl.isEmpty()) {
            plainText.append("Login to CampusJobs: ").append(safeUrl).append("\n\n");
        }
        plainText.append(closingNote).append("\n\nRegards,\nCampusJobs Team\n");

        StringBuilder bodyHtml = new StringBuilder();
        bodyHtml.append("<p style=\"margin:0 0 16px 0;\">Hello ").append(escapeHtml(displayName)).append(",</p>")
                .append("<p style=\"margin:0 0 16px 0;\">").append(escapeHtml(introLine)).append("</p>")
                .append("<div style=\"margin:16px 0;padding:16px 18px;border-radius:8px;background-color:#F8FAFC;border:1px solid #E2E8F0;\">")
                .append("<p style=\"margin:0 0 10px 0;font-weight:600;color:#0F172A;font-size:14px;\">")
                .append(escapeHtml(sectionTitle))
                .append("</p>")
                .append("<ul style=\"margin:0;padding-left:18px;color:#334155;font-size:13px;\">");
        for (String item : highlights) {
            bodyHtml.append("<li style=\"margin:0 0 6px 0;\">").append(escapeHtml(item)).append("</li>");
        }
        bodyHtml.append("</ul></div>")
                .append(actionButtonHtml(safeUrl, "Login to CampusJobs"))
                .append("<p style=\"margin:16px 0 0 0;font-size:13px;color:#64748B;\">")
                .append(escapeHtml(closingNote))
                .append("</p>");

        return new EmailContent(
                "welcome",
                subject,
                plainText.toString(),
                wrapLayout("Welcome to CampusJobs", bodyHtml.toString())
        );
    }

    /**
     * Email verification template dispatched upon new Student/Recruiter registration or resend.
     */
    public EmailContent emailVerification(String fullName, String verificationLink, int expirationMinutes) {
        String displayName = fallbackText(fullName, "there");
        String safeUrl = sanitizeHttpUrl(verificationLink);
        int ttl = Math.max(1, expirationMinutes);
        String ttlLabel = (ttl >= 120 && ttl % 60 == 0) ? (ttl / 60) + " hours" : ttl + " minutes";
        String subject = "Verify Your CampusJobs Email Address";

        String plainText = "Hello " + displayName + ",\n\n"
                + "Welcome to CampusJobs! Confirming your email address helps keep your account secure and ensures we can reach you with important updates.\n\n"
                + "Please verify your email address before signing in:\n"
                + (!safeUrl.isEmpty() ? safeUrl : (verificationLink == null ? "" : verificationLink.trim())) + "\n\n"
                + "This verification link expires in " + ttlLabel + " and can only be used once.\n"
                + "If this link expires, visit the CampusJobs login or verification page to request a new verification email.\n\n"
                + "Security notice: If you did not create a CampusJobs account, you can safely ignore this email—no account access will be granted without verification.\n\n"
                + "Regards,\nCampusJobs Team\n";

        String bodyHtml = "<p style=\"margin:0 0 16px 0;\">Hello " + escapeHtml(displayName) + ",</p>"
                + "<p style=\"margin:0 0 16px 0;\">Welcome to <strong>CampusJobs</strong>! Please verify that you own this email address so we can activate your sign-in access and keep your account secure.</p>"
                + actionButtonHtml(safeUrl, "Verify Email Address")
                + "<p style=\"margin:16px 0;font-size:13px;color:#64748B;\">This verification link expires in <strong>"
                + escapeHtml(ttlLabel) + "</strong> and can only be used once. If it expires, you can request a fresh verification link from the CampusJobs sign-in page.</p>"
                + (!safeUrl.isEmpty()
                    ? "<p style=\"margin:0 0 16px 0;word-break:break-all;font-size:12px;color:#2563EB;\">"
                        + escapeHtml(safeUrl) + "</p>"
                    : "")
                + "<div style=\"margin:16px 0 0 0;padding:12px 16px;border-radius:8px;background-color:#F8FAFC;border:1px solid #E2E8F0;font-size:12px;color:#64748B;\">"
                + "<strong style=\"color:#0F172A;\">Security note:</strong> If you did not create a CampusJobs account, you can safely ignore this email. No account access is granted without email verification."
                + "</div>";

        return new EmailContent(
                "email-verification",
                subject,
                plainText,
                wrapLayout("Verify Your Email Address", bodyHtml)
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
