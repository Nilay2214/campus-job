package com.placement.service;

import com.placement.exception.EmailDeliveryException;
import com.placement.exception.EmailDeliveryException.FailureReason;
import com.placement.exception.ServiceUnavailableException;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Production-ready SMTP email service supporting plain-text, HTML/multipart messages,
 * reusable escaped templates, safe development simulation, and bounded asynchronous delivery.
 */
@Service
public class EmailService {

    public record EmailDeliveryResult(
            boolean sent,
            boolean simulated,
            FailureReason failureReason,
            String message
    ) {
        public static EmailDeliveryResult sentSuccess() {
            return new EmailDeliveryResult(true, false, null, "Email dispatched successfully.");
        }

        public static EmailDeliveryResult simulatedSuccess() {
            return new EmailDeliveryResult(false, true, null, "Email simulated (SMTP disabled or unconfigured).");
        }

        public static EmailDeliveryResult failure(FailureReason reason, String message) {
            return new EmailDeliveryResult(false, false, reason, message);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final Pattern SAFE_EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final JavaMailSender mailSender;
    private final EmailTemplateService templateService;
    private final boolean emailEnabled;
    private final String fromEmail;
    private Environment environment;

    @Autowired(required = false)
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    /**
     * Backward-compatible 5-argument constructor used in unit tests.
     */
    public EmailService(
            String mailHost,
            String mailUsername,
            String fromEmail,
            boolean mailEnabledFlag,
            JavaMailSender mailSender) {
        this(mailHost, mailUsername, fromEmail, mailEnabledFlag, mailSender, new EmailTemplateService());
    }

    @Autowired
    public EmailService(
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${spring.mail.from:noreply@campusjob.com}") String fromEmail,
            @Value("${app.mail.enabled:true}") boolean mailEnabledFlag,
            @Autowired(required = false) JavaMailSender mailSender,
            EmailTemplateService templateService) {
        this.mailSender = mailSender;
        this.templateService = templateService != null ? templateService : new EmailTemplateService();
        this.fromEmail = (fromEmail == null || fromEmail.isBlank()) ? "noreply@campusjob.com" : fromEmail.trim();

        boolean isLocalHost = mailHost != null
                && (mailHost.contains("localhost")
                || mailHost.contains("127.0.0.1")
                || mailHost.contains("mailpit")
                || mailHost.contains("mailhog"));
        boolean hasHost = mailHost != null && !mailHost.isBlank();
        boolean malformedHost = hasHost && (mailHost.contains("@") || mailHost.trim().chars().anyMatch(Character::isWhitespace));
        boolean hasCredentials = mailUsername != null && !mailUsername.isBlank();
        this.emailEnabled = mailEnabledFlag && hasHost && !malformedHost && (hasCredentials || isLocalHost);

        if (malformedHost) {
            log.error("Invalid MAIL_HOST configuration detected (contains '@' or whitespace; check that MAIL_HOST and MAIL_USERNAME are not swapped). Email delivery is disabled.");
        } else if (!this.emailEnabled) {
            log.warn("Email delivery is in SIMULATION mode (SMTP unconfigured or app.mail.enabled=false). Real emails will not be dispatched.");
        } else {
            log.info("Email delivery is ENABLED via SMTP host: {}", mailHost.trim());
        }
    }

    /**
     * Critical synchronous password reset email dispatch.
     * Preserves anti-enumeration safety and throws ServiceUnavailableException in prod if unconfigured or dispatch fails.
     */
    public void sendPasswordResetEmail(String to, String resetLink, int expirationMinutes) {
        EmailTemplateService.EmailContent content = templateService.passwordReset(resetLink, expirationMinutes);

        if (!emailEnabled || mailSender == null) {
            if (isProdProfile()) {
                log.error("Password reset email aborted in production: SMTP delivery is not configured.");
                throw new ServiceUnavailableException("Password reset email service is currently unavailable.");
            }
            log.info("[DEVELOPMENT SIMULATION] Password reset email simulated for {} (reset link suppressed from logs).",
                    maskEmail(to));
            return;
        }

        if (!isValidRecipientEmail(to)) {
            log.error("Password reset email aborted: invalid recipient format.");
            throw new IllegalArgumentException("Invalid recipient email address");
        }

        // Preserve SimpleMailMessage compatibility when MailSender does not produce a MimeMessage (e.g. basic mock),
        // while delivering multipart HTML + plain text when MimeMessage is available.
        MimeMessage mimePreview = safeCreateMimeMessage();
        if (mimePreview == null) {
            try {
                SimpleMailMessage message = buildPlainTextMessage(to.trim(), content.subject(), content.plainTextBody());
                mailSender.send(message);
                log.info("Dispatched password reset email to {} (plain text).", maskEmail(to));
            } catch (MailException ex) {
                FailureReason reason = classifyMailException(ex);
                log.error("Password reset email failed [reason={}] for {}: {}",
                        reason, maskEmail(to), sanitizeLogMessage(ex.getMessage()));
                if (isProdProfile()) {
                    throw new ServiceUnavailableException("Password reset email service is currently unavailable.");
                }
            }
            return;
        }

        try {
            dispatchMultipartMimeMessage(mimePreview, to.trim(), content.subject(), content.plainTextBody(), content.htmlBody());
            log.info("Dispatched multipart password reset email to {}.", maskEmail(to));
        } catch (EmailDeliveryException ex) {
            Throwable root = getRootCause(ex);
            log.error("Password reset email failed [reason={}, rootCause={}] for {}: {}",
                    ex.getReason(),
                    root != null ? root.getClass().getSimpleName() : "unknown",
                    maskEmail(to),
                    ex.getMessage());
            if (isProdProfile()) {
                throw new ServiceUnavailableException("Password reset email service is currently unavailable.");
            }
        }
    }

    /**
     * Backward-compatible plain-text email dispatch.
     * Logs categorized errors safely without crashing callers that opt into best-effort plain text.
     */
    public void sendPlainText(String to, String subject, String body) {
        if (!isValidRecipientEmail(to)) {
            log.error("Plain-text email skipped [reason={}]: invalid recipient address.", FailureReason.INVALID_RECIPIENT);
            return;
        }
        String safeSubject = sanitizeHeaderText(subject);

        if (!emailEnabled || mailSender == null) {
            if (isProdProfile()) {
                log.error("Email delivery aborted in production: SMTP delivery is not configured.");
                return;
            }
            log.info("[DEVELOPMENT SIMULATION] Plain-text email simulated for {} with subject '{}'.",
                    maskEmail(to), safeSubject);
            return;
        }

        try {
            SimpleMailMessage message = buildPlainTextMessage(to.trim(), safeSubject, body == null ? "" : body);
            mailSender.send(message);
            log.info("Successfully sent plain-text email to {} with subject '{}'.", maskEmail(to), safeSubject);
        } catch (MailException ex) {
            FailureReason reason = classifyMailException(ex);
            log.error("Failed to send plain-text email [reason={}] to {} with subject '{}': {}",
                    reason, maskEmail(to), safeSubject, sanitizeLogMessage(ex.getMessage()));
        }
    }

    /**
     * Send an HTML email via MimeMessageHelper. Fails loudly with EmailDeliveryException on invalid recipient or SMTP error.
     */
    public EmailDeliveryResult sendHtmlEmail(String to, String subject, String htmlBody) {
        return sendEmail(to, subject, null, htmlBody);
    }

    /**
     * Send a reusable template email synchronously and fail explicitly on delivery errors.
     */
    public EmailDeliveryResult sendTemplateEmail(String to, EmailTemplateService.EmailContent content) {
        if (content == null) {
            throw new IllegalArgumentException("Email template content must not be null");
        }
        return sendEmail(to, content.subject(), content.plainTextBody(), content.htmlBody());
    }

    /**
     * Core synchronous MIME email dispatcher supporting HTML-only or multipart (plain text + HTML).
     */
    public EmailDeliveryResult sendEmail(String to, String subject, String plainTextBody, String htmlBody) {
        if (!isValidRecipientEmail(to)) {
            log.error("Email delivery rejected [reason={}]: invalid recipient.", FailureReason.INVALID_RECIPIENT);
            throw new EmailDeliveryException(FailureReason.INVALID_RECIPIENT, "Invalid recipient email address.");
        }

        String safeSubject = sanitizeHeaderText(subject);
        if (safeSubject.isBlank()) {
            throw new EmailDeliveryException(FailureReason.MESSAGE_BUILD_ERROR, "Email subject must not be blank.");
        }

        if (!emailEnabled || mailSender == null) {
            if (isProdProfile()) {
                log.error("Email delivery aborted in production: SMTP delivery is not configured.");
                throw new EmailDeliveryException(FailureReason.UNCONFIGURED, "SMTP email delivery is not configured.");
            }
            log.info("[DEVELOPMENT SIMULATION] Email delivery simulated for {} with subject '{}'.",
                    maskEmail(to), safeSubject);
            return EmailDeliveryResult.simulatedSuccess();
        }

        MimeMessage mimeMessage = safeCreateMimeMessage();
        if (mimeMessage == null) {
            throw new EmailDeliveryException(
                    FailureReason.MESSAGE_BUILD_ERROR,
                    "JavaMailSender could not construct a MIME message."
            );
        }

        dispatchMultipartMimeMessage(mimeMessage, to.trim(), safeSubject, plainTextBody, htmlBody);
        log.info("Successfully sent MIME email to {} with subject '{}'.", maskEmail(to), safeSubject);
        return EmailDeliveryResult.sentSuccess();
    }

    /**
     * Bounded asynchronous delivery for non-critical transactional templates.
     * Captures and logs delivery exceptions rather than letting failures silently disappear.
     */
    @Async("mailTaskExecutor")
    public CompletableFuture<EmailDeliveryResult> sendTemplateEmailAsync(
            String to,
            EmailTemplateService.EmailContent content
    ) {
        try {
            EmailDeliveryResult result = sendTemplateEmail(to, content);
            return CompletableFuture.completedFuture(result);
        } catch (EmailDeliveryException ex) {
            log.error("Async email failed [reason={}] for {}: {}",
                    ex.getReason(), maskEmail(to), ex.getMessage());
            return CompletableFuture.completedFuture(EmailDeliveryResult.failure(ex.getReason(), ex.getMessage()));
        } catch (RuntimeException ex) {
            log.error("Unexpected async email error for {}: {}", maskEmail(to), sanitizeLogMessage(ex.getMessage()));
            return CompletableFuture.completedFuture(
                    EmailDeliveryResult.failure(FailureReason.SEND_FAILED, "Unexpected email dispatch failure.")
            );
        }
    }

    public boolean isEmailEnabled() {
        return emailEnabled;
    }

    public String getFromEmail() {
        return fromEmail;
    }

    public boolean isProductionWithoutEmail() {
        return isProdProfile() && (!emailEnabled || mailSender == null);
    }

    public boolean isValidRecipientEmail(String email) {
        if (email == null) {
            return false;
        }
        if (email.indexOf('\r') >= 0 || email.indexOf('\n') >= 0) {
            return false;
        }
        String trimmed = email.trim();
        return !trimmed.isEmpty() && trimmed.length() <= 254 && SAFE_EMAIL_PATTERN.matcher(trimmed).matches();
    }

    private SimpleMailMessage buildPlainTextMessage(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        return message;
    }

    private void dispatchMultipartMimeMessage(
            MimeMessage mimeMessage,
            String to,
            String subject,
            String plainTextBody,
            String htmlBody
    ) {
        try {
            boolean hasPlain = plainTextBody != null && !plainTextBody.isBlank();
            boolean hasHtml = htmlBody != null && !htmlBody.isBlank();
            boolean multipart = hasPlain && hasHtml;

            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage,
                    multipart,
                    StandardCharsets.UTF_8.name()
            );
            helper.setFrom(fromEmail);
            helper.setTo(to);
            helper.setSubject(subject);

            if (multipart) {
                helper.setText(plainTextBody, htmlBody);
            } else if (hasHtml) {
                helper.setText(htmlBody, true);
            } else {
                helper.setText(plainTextBody == null ? "" : plainTextBody, false);
            }
        } catch (MessagingException ex) {
            throw new EmailDeliveryException(
                    FailureReason.MESSAGE_BUILD_ERROR,
                    "Failed to construct MIME email message.",
                    ex
            );
        }

        try {
            mailSender.send(mimeMessage);
        } catch (MailException ex) {
            FailureReason reason = classifyMailException(ex);
            Throwable root = getRootCause(ex);
            String rootType = root != null ? root.getClass().getSimpleName() : ex.getClass().getSimpleName();
            String msg = switch (reason) {
                case AUTHENTICATION_FAILED -> "SMTP authentication failed (" + rootType + "). Verify MAIL_USERNAME and MAIL_PASSWORD.";
                case CONNECTION_TIMEOUT -> "SMTP connection timed out (" + rootType + "). Check MAIL_HOST, MAIL_PORT, and TLS settings.";
                default -> "SMTP dispatch failed (" + rootType + ").";
            };
            throw new EmailDeliveryException(reason, msg, ex);
        }
    }

    private Throwable getRootCause(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null && cursor.getCause() != null && cursor.getCause() != cursor) {
            cursor = cursor.getCause();
        }
        return cursor;
    }

    private FailureReason classifyMailException(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof MailAuthenticationException || cursor instanceof AuthenticationFailedException) {
                return FailureReason.AUTHENTICATION_FAILED;
            }
            if (cursor instanceof SocketTimeoutException) {
                return FailureReason.CONNECTION_TIMEOUT;
            }
            String message = cursor.getMessage();
            if (message != null) {
                String lower = message.toLowerCase();
                if (lower.contains("authentication failed") || lower.contains("invalid credentials")) {
                    return FailureReason.AUTHENTICATION_FAILED;
                }
                if (lower.contains("timed out") || lower.contains("timeout") || lower.contains("connect timed out")) {
                    return FailureReason.CONNECTION_TIMEOUT;
                }
            }
            cursor = cursor.getCause();
        }
        return FailureReason.SEND_FAILED;
    }

    private MimeMessage safeCreateMimeMessage() {
        try {
            return mailSender.createMimeMessage();
        } catch (RuntimeException ex) {
            log.warn("Could not initialize MimeMessage: {}", sanitizeLogMessage(ex.getMessage()));
            return null;
        }
    }

    private String sanitizeHeaderText(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n]+", " ").trim();
    }

    private String sanitizeLogMessage(String message) {
        if (message == null || message.isBlank()) {
            return "unknown mail error";
        }
        return message.replaceAll("[\\r\\n]+", " ");
    }

    public static String maskEmailAddress(String email) {
        if (email == null || !email.contains("@")) {
            return "[invalid-email]";
        }
        String trimmed = email.trim();
        int at = trimmed.indexOf('@');
        if (at <= 2) {
            return "***" + trimmed.substring(at);
        }
        return trimmed.substring(0, 2) + "***" + trimmed.substring(at);
    }

    private String maskEmail(String email) {
        return maskEmailAddress(email);
    }

    private boolean isProdProfile() {
        if (environment == null || environment.getActiveProfiles() == null) {
            return false;
        }
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "prod".equalsIgnoreCase(p));
    }
}
