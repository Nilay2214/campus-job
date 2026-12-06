package com.placement.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.placement.entity.User;
import com.placement.event.UserRegisteredEvent;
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
class WelcomeEmailEventListenerTest {

    @Mock
    private EmailService emailService;

    private EmailTemplateService templateService;
    private WelcomeEmailEventListener listener;

    @BeforeEach
    void setUp() {
        templateService = spy(new EmailTemplateService());
        listener = new WelcomeEmailEventListener(
                emailService,
                templateService,
                "https://campus-job-amber.vercel.app/"
        );
    }

    @Test
    void studentRegistrationEvent_buildsStudentTemplateWithLoginUrlAndDispatchesAsync() {
        when(emailService.isValidRecipientEmail("aarav.sharma@example.com")).thenReturn(true);
        when(emailService.sendTemplateEmailAsync(anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(EmailDeliveryResult.sentSuccess()));

        listener.onUserRegistered(new UserRegisteredEvent(
                10L, "aarav.sharma@example.com", "Aarav Sharma", User.Role.STUDENT));

        verify(templateService).welcome("Aarav Sharma", "Student", "https://campus-job-amber.vercel.app/login");

        ArgumentCaptor<EmailContent> contentCaptor = ArgumentCaptor.forClass(EmailContent.class);
        verify(emailService).sendTemplateEmailAsync(eq("aarav.sharma@example.com"), contentCaptor.capture());
        assertEquals("Welcome to CampusJobs – Your Career Journey Starts Here!", contentCaptor.getValue().subject());
        assertTrue(contentCaptor.getValue().htmlBody().contains("https://campus-job-amber.vercel.app/login"));
    }

    @Test
    void recruiterRegistrationEvent_buildsRecruiterTemplateWithLoginUrlAndDispatchesAsync() {
        when(emailService.isValidRecipientEmail("recruiter@acme.com")).thenReturn(true);
        when(emailService.sendTemplateEmailAsync(anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(EmailDeliveryResult.sentSuccess()));

        listener.onUserRegistered(new UserRegisteredEvent(
                11L, "recruiter@acme.com", "Priya Nair", User.Role.RECRUITER));

        verify(templateService).welcome("Priya Nair", "Recruiter", "https://campus-job-amber.vercel.app/login");

        ArgumentCaptor<EmailContent> contentCaptor = ArgumentCaptor.forClass(EmailContent.class);
        verify(emailService).sendTemplateEmailAsync(eq("recruiter@acme.com"), contentCaptor.capture());
        assertEquals("Welcome to CampusJobs – Start Hiring Talent!", contentCaptor.getValue().subject());
        assertTrue(contentCaptor.getValue().htmlBody().contains("Post job opportunities"));
    }

    @Test
    void syntheticPhoneEmail_isSkippedAndNeverDispatched() {
        listener.onUserRegistered(new UserRegisteredEvent(
                12L, "phone_919876543210@phone.campusjob.local", "Mobile User", User.Role.STUDENT));

        verify(emailService, never()).sendTemplateEmailAsync(anyString(), any());
        verifyNoInteractions(templateService);
    }

    @Test
    void adminRole_isExcludedFromWelcomeEmails() {
        listener.onUserRegistered(new UserRegisteredEvent(
                1L, "admin@example.com", "Platform Admin", User.Role.ADMIN));

        verify(emailService, never()).sendTemplateEmailAsync(anyString(), any());
        verifyNoInteractions(templateService);
    }

    @Test
    void asyncDeliveryFailure_andRejectedExecutor_areCapturedSafelyWithoutLeakingRawEmail() {
        Logger logger = (Logger) LoggerFactory.getLogger(WelcomeEmailEventListener.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            when(emailService.isValidRecipientEmail("student.secret@example.com")).thenReturn(true);
            when(emailService.sendTemplateEmailAsync(anyString(), any()))
                    .thenReturn(CompletableFuture.completedFuture(
                            EmailDeliveryResult.failure(FailureReason.SEND_FAILED, "SMTP outage")))
                    .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Async transport boom")))
                    .thenThrow(new RejectedExecutionException("Queue saturated"));

            UserRegisteredEvent event = new UserRegisteredEvent(
                    15L, "student.secret@example.com", "Secret User", User.Role.STUDENT);

            assertDoesNotThrow(() -> listener.onUserRegistered(event));
            assertDoesNotThrow(() -> listener.onUserRegistered(event));
            assertDoesNotThrow(() -> listener.onUserRegistered(event));

            String logs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);

            assertTrue(logs.contains("st***@example.com"));
            assertFalse(logs.contains("student.secret@example.com"));
            assertFalse(logs.contains("Secret User"));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
