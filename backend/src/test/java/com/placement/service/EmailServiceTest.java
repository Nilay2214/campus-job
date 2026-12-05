package com.placement.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.placement.exception.ServiceUnavailableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Test
    void sendPasswordResetEmail_whenEmailEnabled_sendsFormattedMessage() {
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
}
