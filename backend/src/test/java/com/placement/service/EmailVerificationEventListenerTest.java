package com.placement.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.placement.entity.User;
import com.placement.event.VerificationEmailRequestedEvent;
import com.placement.exception.EmailDeliveryException.FailureReason;
import com.placement.service.EmailService.EmailDeliveryResult;
import com.placement.service.EmailTemplateService.EmailContent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailVerificationEventListenerTest {

    @Mock
    private EmailService emailService;

    private EmailTemplateService templateService;
    private EmailVerificationEventListener listener;

    @BeforeEach
    void setUp() {
        templateService = spy(new EmailTemplateService());
        listener = new EmailVerificationEventListener(
                emailService,
                templateService,
                "https://campus-job-amber.vercel.app/"
        );
    }

    @Test
    void verificationEvent_buildsUrlAndDispatchesAsyncEmail() {
        when(emailService.isValidRecipientEmail("student@example.com")).thenReturn(true);
        when(emailService.sendTemplateEmailAsync(anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(EmailDeliveryResult.sentSuccess()));

        listener.onVerificationEmailRequested(new VerificationEmailRequestedEvent(
                10L, "student@example.com", "Aarav Sharma", User.Role.STUDENT, "raw_tok_abc123", 24));

        verify(templateService).emailVerification(
                "Aarav Sharma",
                "https://campus-job-amber.vercel.app/verify-email?token=raw_tok_abc123",
                1440
        );

        ArgumentCaptor<EmailContent> contentCaptor = ArgumentCaptor.forClass(EmailContent.class);
        verify(emailService).sendTemplateEmailAsync(eq("student@example.com"), contentCaptor.capture());
        assertEquals("Verify Your CampusJobs Email Address", contentCaptor.getValue().subject());
        assertTrue(contentCaptor.getValue().plainTextBody().contains("24 hours"));
    }

    @Test
    void skipsSyntheticPhoneAdminAndBlankToken() {
        listener.onVerificationEmailRequested(new VerificationEmailRequestedEvent(
                1L, "phone_919876543210@phone.campusjob.local", "Mobile User", User.Role.STUDENT, "tok", 24));
        listener.onVerificationEmailRequested(new VerificationEmailRequestedEvent(
                2L, "admin@example.com", "Admin", User.Role.ADMIN, "tok", 24));
        listener.onVerificationEmailRequested(new VerificationEmailRequestedEvent(
                3L, "student@example.com", "Student", User.Role.STUDENT, " ", 24));

        verify(emailService, never()).sendTemplateEmailAsync(anyString(), any());
        verifyNoInteractions(templateService);
    }

    @Test
    void capturesAsyncFailureAndRejectedExecutor_withoutLoggingRawTokenOrEmail() {
        Logger logger = (Logger) LoggerFactory.getLogger(EmailVerificationEventListener.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            when(emailService.isValidRecipientEmail("secret.user@example.com")).thenReturn(true);
            when(emailService.sendTemplateEmailAsync(anyString(), any()))
                    .thenReturn(CompletableFuture.completedFuture(
                            EmailDeliveryResult.failure(FailureReason.SEND_FAILED, "SMTP down")))
                    .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Async fail")))
                    .thenThrow(new RejectedExecutionException("Queue saturated"));

            String secretToken = "very-secret-verification-token-value";
            VerificationEmailRequestedEvent event = new VerificationEmailRequestedEvent(
                    15L, "secret.user@example.com", "Secret User", User.Role.STUDENT, secretToken, 24);

            assertDoesNotThrow(() -> listener.onVerificationEmailRequested(event));
            assertDoesNotThrow(() -> listener.onVerificationEmailRequested(event));
            assertDoesNotThrow(() -> listener.onVerificationEmailRequested(event));

            String logs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);

            assertTrue(logs.contains("se***@example.com"));
            assertFalse(logs.contains("secret.user@example.com"));
            assertFalse(logs.contains(secretToken));
            assertFalse(logs.contains("verify-email?token="));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
