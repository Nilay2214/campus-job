package com.placement.service;

import com.placement.entity.User;
import com.placement.event.VerificationEmailRequestedEvent;
import com.placement.service.EmailService.EmailDeliveryResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;

/**
 * Dispatches verification emails asynchronously only after the registration or resend transaction commits.
 * Never logs raw tokens, verification URLs, or full recipient addresses.
 */
@Component
public class EmailVerificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationEventListener.class);

    private final EmailService emailService;
    private final EmailTemplateService emailTemplateService;
    private final String frontendUrl;

    public EmailVerificationEventListener(
            EmailService emailService,
            EmailTemplateService emailTemplateService,
            @Value("${app.frontend-url:http://localhost:3000}") String frontendUrl
    ) {
        this.emailService = emailService;
        this.emailTemplateService = emailTemplateService;
        this.frontendUrl = frontendUrl;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onVerificationEmailRequested(VerificationEmailRequestedEvent event) {
        dispatchVerificationEmail(event);
    }

    public void dispatchVerificationEmail(VerificationEmailRequestedEvent event) {
        if (!isEligible(event)) {
            return;
        }

        String normalizedEmail = event.email().trim().toLowerCase();
        String maskedEmail = EmailService.maskEmailAddress(normalizedEmail);
        String roleLabel = WelcomeEmailEventListener.toRoleLabel(event.role());
        String verificationUrl = buildVerificationUrl(frontendUrl, event.rawToken());
        int expirationMinutes = Math.max(1, event.expirationHours()) * 60;

        try {
            EmailTemplateService.EmailContent content =
                    emailTemplateService.emailVerification(event.fullName(), verificationUrl, expirationMinutes);
            CompletableFuture<EmailDeliveryResult> future =
                    emailService.sendTemplateEmailAsync(normalizedEmail, content);
            if (future != null) {
                future.whenComplete((result, throwable) -> {
                    if (throwable != null) {
                        log.error("Async {} verification email failed for {}: {}",
                                roleLabel, maskedEmail, throwable.getClass().getSimpleName());
                    } else if (result != null && result.sent()) {
                        log.info("Dispatched {} verification email for {}.", roleLabel, maskedEmail);
                    } else if (result != null && result.simulated()) {
                        log.info("[SIMULATION] Simulated {} verification email for {}.", roleLabel, maskedEmail);
                    } else if (result != null) {
                        log.warn("Async {} verification email did not complete [reason={}] for {}.",
                                roleLabel, result.failureReason(), maskedEmail);
                    }
                });
            }
        } catch (RejectedExecutionException ex) {
            log.error("Mail executor rejected {} verification email for {}: {}",
                    roleLabel, maskedEmail, ex.getClass().getSimpleName());
        } catch (RuntimeException ex) {
            log.error("Failed to schedule {} verification email for {}: {}",
                    roleLabel, maskedEmail, ex.getClass().getSimpleName());
        }
    }

    public boolean isEligible(VerificationEmailRequestedEvent event) {
        if (event == null || event.role() == null || event.rawToken() == null || event.rawToken().isBlank()) {
            return false;
        }
        if (!WelcomeEmailEventListener.isSupportedAccount(event.role(), event.email())) {
            return false;
        }
        return emailService != null && emailService.isValidRecipientEmail(event.email().trim().toLowerCase());
    }

    public static String buildVerificationUrl(String frontendUrl, String rawToken) {
        String base = (frontendUrl == null || frontendUrl.isBlank())
                ? "http://localhost:3000"
                : frontendUrl.trim().replaceAll("/+$", "");
        String encodedToken = URLEncoder.encode(rawToken.trim(), StandardCharsets.UTF_8);
        return base + "/verify-email?token=" + encodedToken;
    }
}
