package com.placement.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.placement.exception.EmailDeliveryException;
import com.placement.exception.EmailDeliveryException.FailureReason;
import com.placement.exception.ServiceUnavailableException;
import com.placement.service.EmailService.EmailDeliveryResult;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;

import java.net.SocketTimeoutException;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    private MimeMessage newMimeMessage() {
        return new MimeMessage(Session.getInstance(new Properties()));
    }

    @Test
    void sendPasswordResetEmail_whenEmailEnabledPlainFallback_sendsFormattedMessage() {
        EmailService service = new EmailService("smtp.example.com", "user@example.com", "noreply@campusjob.com", true, mailSender);
        assertTrue(service.isEmailEnabled());

        service.sendPasswordResetEmail("student@example.com", "http://localhost:3000/reset-password?token=abc123xyz", 30);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());

        SimpleMailMessage sent = captor.getValue();
        assertEquals("noreply@campusjob.com", sent.getFrom());
        assertArrayEquals(new String[]{"student@example.com"}, sent.getTo());
        assertEquals("Campus Job — Password Reset Request", sent.getSubject());
        assertTrue(Objects.requireNonNull(sent.getText()).contains("http://localhost:3000/reset-password?token=abc123xyz"));
        assertTrue(sent.getText().contains("30 minutes"));
    }

    @Test
    void sendPasswordResetEmail_whenMimeSupported_sendsMultipartHtmlAndText() throws Exception {
        MimeMessage mime = newMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(mime);

        EmailService service = new EmailService("smtp.example.com", "user@example.com", "support@campusjob.com", true, mailSender);
        service.sendPasswordResetEmail("student@example.com", "https://campus-job-amber.vercel.app/reset-password?token=tok99", 30);

        verify(mailSender).send(mime);
        assertEquals("Campus Job — Password Reset Request", mime.getSubject());
        assertEquals("support@campusjob.com", mime.getFrom()[0].toString());
        assertTrue(mime.getContent() instanceof Multipart);
    }

    @Test
    void sendPasswordResetEmail_whenEmailDisabledInDev_doesNotInvokeMailSender_andDoesNotLogResetLink() {
        Logger logger = (Logger) LoggerFactory.getLogger(EmailService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            EmailService service = new EmailService("", "", "noreply@campusjob.com", false, mailSender);
            assertFalse(service.isEmailEnabled());

            String secretToken = "secret-reset-token-abc123xyz";
            String resetLink = "http://localhost:3000/reset-password?token=" + secretToken;
            service.sendPasswordResetEmail("student@example.com", resetLink, 30);

            verify(mailSender, never()).send(any(SimpleMailMessage.class));
            verify(mailSender, never()).send(any(MimeMessage.class));
            String joinedLogs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);
            assertFalse(joinedLogs.contains(secretToken), "Reset token must never be logged");
            assertFalse(joinedLogs.contains(resetLink), "Reset URL must never be logged");
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void sendPasswordResetEmail_whenProdWithoutEmail_failsSafelyWithServiceUnavailable() {
        EmailService service = new EmailService("", "", "noreply@campusjob.com", false, mailSender);
        MockEnvironment prodEnv = new MockEnvironment().withProperty("dummy", "1");
        prodEnv.setActiveProfiles("prod");
        service.setEnvironment(prodEnv);

        assertTrue(service.isProductionWithoutEmail());
        assertThrows(ServiceUnavailableException.class, () ->
                service.sendPasswordResetEmail("student@example.com", "http://app/reset-password?token=secret", 30));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendPlainText_whenMailExceptionThrown_handlesGracefullyWithoutCrashing() {
        EmailService service = new EmailService("smtp.example.com", "user@example.com", "noreply@campusjob.com", true, mailSender);
        doThrow(new MailSendException("SMTP server unreachable")).when(mailSender).send(any(SimpleMailMessage.class));

        assertDoesNotThrow(() -> service.sendPlainText("student@example.com", "Test Subject", "Test Body"));
    }

    @Test
    void sendHtmlEmail_whenEnabled_deliversMimeMessageWithConfigurableSender() throws Exception {
        MimeMessage mime = newMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(mime);

        EmailService service = new EmailService("smtp.example.com", "mailer@example.com", "custom@campusjobs.io", true, mailSender);
        EmailDeliveryResult result = service.sendHtmlEmail(
                "candidate@example.com",
                "Welcome Subject",
                "<html><body><h1>Hello</h1></body></html>"
        );

        assertTrue(result.sent());
        assertFalse(result.simulated());
        verify(mailSender).send(mime);
        assertEquals("custom@campusjobs.io", mime.getFrom()[0].toString());
        assertEquals("candidate@example.com", mime.getAllRecipients()[0].toString());
        assertEquals("Welcome Subject", mime.getSubject());
    }

    @Test
    void sendTemplateEmail_whenBothPlainAndHtmlProvided_sendsAlternativeMultipart() throws Exception {
        MimeMessage mime = newMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(mime);

        EmailTemplateService templates = new EmailTemplateService();
        EmailService service = new EmailService("smtp.example.com", "mailer", "noreply@campusjob.com", true, mailSender, templates);

        EmailTemplateService.EmailContent content = templates.applicationSubmitted(
                "Aarav",
                "Software Engineer",
                "Acme Corp",
                "https://campus-job-amber.vercel.app/applications"
        );
        EmailDeliveryResult result = service.sendTemplateEmail("aarav@example.com", content);

        assertTrue(result.sent());
        verify(mailSender).send(mime);
        assertTrue(mime.getContent() instanceof Multipart);
        Multipart root = (Multipart) mime.getContent();
        assertTrue(root.getCount() >= 1);
        BodyPart firstPart = root.getBodyPart(0);
        assertNotNull(firstPart);
    }

    @Test
    void sendHtmlEmail_whenInvalidOrInjectedRecipient_rejectsWithoutCallingMailSender() {
        EmailService service = new EmailService("smtp.example.com", "mailer", "noreply@campusjob.com", true, mailSender);

        EmailDeliveryException malformed = assertThrows(EmailDeliveryException.class,
                () -> service.sendHtmlEmail("not-an-email", "Hello", "<p>Hi</p>"));
        assertEquals(FailureReason.INVALID_RECIPIENT, malformed.getReason());

        EmailDeliveryException crlf = assertThrows(EmailDeliveryException.class,
                () -> service.sendHtmlEmail("user@example.com\r\nBcc:attacker@evil.com", "Hello", "<p>Hi</p>"));
        assertEquals(FailureReason.INVALID_RECIPIENT, crlf.getReason());

        assertThrows(IllegalArgumentException.class,
                () -> service.sendPasswordResetEmail("bad-email", "https://app/reset?token=1", 30));

        verify(mailSender, never()).send(any(MimeMessage.class));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendHtmlEmail_whenSmtpAuthFails_throwsAuthenticationFailedReason() {
        MimeMessage mime = newMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(mime);
        doThrow(new MailAuthenticationException("Authentication failed")).when(mailSender).send(any(MimeMessage.class));

        EmailService service = new EmailService("smtp.example.com", "mailer", "noreply@campusjob.com", true, mailSender);

        EmailDeliveryException ex = assertThrows(EmailDeliveryException.class,
                () -> service.sendHtmlEmail("user@example.com", "Subject", "<p>Hello</p>"));
        assertEquals(FailureReason.AUTHENTICATION_FAILED, ex.getReason());
    }

    @Test
    void sendHtmlEmail_whenSmtpConnectionTimesOut_throwsConnectionTimeoutReason() {
        MimeMessage mime = newMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(mime);
        doThrow(new MailSendException("Failed", new SocketTimeoutException("connect timed out")))
                .when(mailSender).send(any(MimeMessage.class));

        EmailService service = new EmailService("smtp.example.com", "mailer", "noreply@campusjob.com", true, mailSender);

        EmailDeliveryException ex = assertThrows(EmailDeliveryException.class,
                () -> service.sendHtmlEmail("user@example.com", "Subject", "<p>Hello</p>"));
        assertEquals(FailureReason.CONNECTION_TIMEOUT, ex.getReason());
    }

    @Test
    void sendPasswordResetEmail_inProdWhenSmtpFails_throwsServiceUnavailableInsteadOfFalseSuccess() {
        MimeMessage mime = newMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(mime);
        doThrow(new MailAuthenticationException("Invalid login")).when(mailSender).send(any(MimeMessage.class));

        EmailService service = new EmailService("smtp.example.com", "mailer", "noreply@campusjob.com", true, mailSender);
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        service.setEnvironment(prodEnv);

        assertThrows(ServiceUnavailableException.class, () ->
                service.sendPasswordResetEmail("student@example.com", "https://app/reset-password?token=tok", 30));
    }

    @Test
    void sendTemplateEmailAsync_whenDeliveryFails_returnsTrackedFailureResult() throws Exception {
        MimeMessage mime = newMimeMessage();
        when(mailSender.createMimeMessage()).thenReturn(mime);
        doThrow(new MailSendException("Timeout", new SocketTimeoutException("Read timed out")))
                .when(mailSender).send(any(MimeMessage.class));

        EmailTemplateService templates = new EmailTemplateService();
        EmailService service = new EmailService("smtp.example.com", "mailer", "noreply@campusjob.com", true, mailSender, templates);

        CompletableFuture<EmailDeliveryResult> future = service.sendTemplateEmailAsync(
                "student@example.com",
                templates.welcome("Aarav", "Student", "https://campus-job-amber.vercel.app/login")
        );

        EmailDeliveryResult result = future.get();
        assertFalse(result.sent());
        assertFalse(result.simulated());
        assertEquals(FailureReason.CONNECTION_TIMEOUT, result.failureReason());
    }

    @Test
    void constructor_whenMailHostContainsAtSignAsSwappedLogin_disablesEmailAndDoesNotLogHostValue() {
        Logger logger = (Logger) LoggerFactory.getLogger(EmailService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            String swappedLogin = "c6f1d3001@smtp-brevo.com";
            EmailService service = new EmailService(swappedLogin, "smtp-relay.brevo.com", "noreply@campusjob.com", true, mailSender);
            MockEnvironment prodEnv = new MockEnvironment();
            prodEnv.setActiveProfiles("prod");
            service.setEnvironment(prodEnv);

            assertFalse(service.isEmailEnabled());
            assertTrue(service.isProductionWithoutEmail());

            String joinedLogs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);
            assertTrue(joinedLogs.contains("Invalid MAIL_HOST configuration detected"));
            assertFalse(joinedLogs.contains(swappedLogin), "Swapped credential/login in MAIL_HOST must not be logged");
        } finally {
            logger.detachAppender(appender);
        }
    }
}
