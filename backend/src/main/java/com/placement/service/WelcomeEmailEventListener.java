package com.placement.service;

import com.placement.entity.User;
import com.placement.event.UserEmailVerifiedEvent;
import com.placement.event.UserRegisteredEvent;
import com.placement.service.EmailService.EmailDeliveryResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;

/**
 * Dispatches role-appropriate welcome emails only after user registration transactions commit.
 * Reuses the bounded async mail executor and isolates all delivery failures from account creation.
 */
@Component
public class WelcomeEmailEventListener {

    private static final Logger log = LoggerFactory.getLogger(WelcomeEmailEventListener.class);
    public static final String SYNTHETIC_PHONE_EMAIL_DOMAIN = "@phone.campusjob.local";
    public static final String DEMO_EMAIL_DOMAIN = "@demo.campusjobs.invalid";

    private final EmailService emailService;
    private final EmailTemplateService emailTemplateService;
    private final String frontendUrl;

    public WelcomeEmailEventListener(
            EmailService emailService,
            EmailTemplateService emailTemplateService,
            @Value("${app.frontend-url:http://localhost:3000}") String frontendUrl
    ) {
        this.emailService = emailService;
        this.emailTemplateService = emailTemplateService;
        this.frontendUrl = frontendUrl;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserRegistered(UserRegisteredEvent event) {
        dispatchWelcomeEmail(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserEmailVerified(UserEmailVerifiedEvent event) {
        if (event == null) {
            return;
        }
        dispatchWelcomeEmail(new UserRegisteredEvent(
                event.userId(),
                event.email(),
                event.fullName(),
                event.role()
        ));
    }

    /**
     * Builds and schedules an async welcome email if the registered account is an eligible Student or Recruiter.
     */
    public void dispatchWelcomeEmail(UserRegisteredEvent event) {
        if (!isEligibleForWelcomeEmail(event)) {
            return;
        }

        String normalizedEmail = event.email().trim().toLowerCase();
        String maskedEmail = EmailService.maskEmailAddress(normalizedEmail);
        String roleLabel = toRoleLabel(event.role());
        String loginUrl = buildLoginUrl(frontendUrl);

        try {
            EmailTemplateService.EmailContent content =
                    emailTemplateService.welcome(event.fullName(), roleLabel, loginUrl);
            CompletableFuture<EmailDeliveryResult> future =
                    emailService.sendTemplateEmailAsync(normalizedEmail, content);
            if (future != null) {
                future.whenComplete((result, throwable) -> {
                    if (throwable != null) {
                        log.error("Async {} welcome email failed for {}: {}",
                                roleLabel, maskedEmail, throwable.getClass().getSimpleName());
                    } else if (result != null && result.sent()) {
                        log.info("Dispatched {} welcome email for {}.", roleLabel, maskedEmail);
                    } else if (result != null && result.simulated()) {
                        log.info("[SIMULATION] Simulated {} welcome email for {}.", roleLabel, maskedEmail);
                    } else if (result != null) {
                        log.warn("Async {} welcome email did not complete [reason={}] for {}.",
                                roleLabel, result.failureReason(), maskedEmail);
                    }
                });
            }
        } catch (RejectedExecutionException ex) {
            log.error("Mail executor rejected {} welcome email for {}: {}",
                    roleLabel, maskedEmail, ex.getClass().getSimpleName());
        } catch (RuntimeException ex) {
            log.error("Failed to schedule {} welcome email for {}: {}",
                    roleLabel, maskedEmail, ex.getClass().getSimpleName());
        }
    }

    public boolean isEligibleForWelcomeEmail(UserRegisteredEvent event) {
        if (event == null || !isSupportedAccount(event.role(), event.email())) {
            return false;
        }
        String normalizedEmail = event.email().trim().toLowerCase();
        return emailService != null && emailService.isValidRecipientEmail(normalizedEmail);
    }

    public static boolean isSupportedAccount(User.Role role, String email) {
        if (role != User.Role.STUDENT && role != User.Role.RECRUITER) {
            return false;
        }
        if (email == null || email.isBlank()) {
            return false;
        }
        String normalized = email.trim().toLowerCase();
        return !normalized.endsWith(SYNTHETIC_PHONE_EMAIL_DOMAIN)
                && !normalized.endsWith(DEMO_EMAIL_DOMAIN);
    }

    public static String toRoleLabel(User.Role role) {
        return role == User.Role.RECRUITER ? "Recruiter" : "Student";
    }

    public static String buildLoginUrl(String frontendUrl) {
        String base = (frontendUrl == null || frontendUrl.isBlank())
                ? "http://localhost:3000"
                : frontendUrl.trim().replaceAll("/+$", "");
        return base + "/login";
    }
}
