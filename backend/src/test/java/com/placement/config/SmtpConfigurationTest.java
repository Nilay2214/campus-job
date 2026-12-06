package com.placement.config;

import com.placement.service.EmailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.TestPropertySource;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "DB_URL=jdbc:h2:mem:smtptest;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "DB_USERNAME=sa",
        "DB_PASSWORD=test",
        "DDL_AUTO=create-drop",
        "JWT_SECRET=test-only-insecure-secret-not-for-production-0000000000",
        "MAIL_HOST=smtp.provider.example.com",
        "MAIL_PORT=587",
        "MAIL_USERNAME=smtp-user@example.com",
        "MAIL_PASSWORD=smtp-secret-token",
        "MAIL_FROM=campus@example.com",
        "MAIL_SMTP_AUTH=true",
        "MAIL_SMTP_STARTTLS_ENABLE=true",
        "MAIL_ASYNC_CORE_POOL_SIZE=2",
        "MAIL_ASYNC_MAX_POOL_SIZE=4",
        "MAIL_ASYNC_QUEUE_CAPACITY=50"
})
@TestPropertySource(locations = "file:src/main/resources/application.properties")
class SmtpConfigurationTest {

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private EmailService emailService;

    @Autowired
    @Qualifier("mailTaskExecutor")
    private ThreadPoolTaskExecutor mailTaskExecutor;

    @Autowired
    private AsyncMailConfig asyncMailConfig;

    @Test
    void smtpEnvironmentVariablesBindToJavaMailSenderAndEmailService() {
        assertInstanceOf(JavaMailSenderImpl.class, mailSender);
        JavaMailSenderImpl impl = (JavaMailSenderImpl) mailSender;

        assertEquals("smtp.provider.example.com", impl.getHost());
        assertEquals(587, impl.getPort());
        assertEquals("smtp-user@example.com", impl.getUsername());
        assertEquals("smtp-secret-token", impl.getPassword());

        Properties props = impl.getJavaMailProperties();
        assertEquals("true", props.getProperty("mail.smtp.auth"));
        assertEquals("true", props.getProperty("mail.smtp.starttls.enable"));

        assertTrue(emailService.isEmailEnabled());
        assertEquals("campus@example.com", emailService.getFromEmail());
    }

    @Test
    void asyncMailExecutorIsBoundedAndHasUncaughtExceptionHandler() {
        assertEquals(2, mailTaskExecutor.getCorePoolSize());
        assertEquals(4, mailTaskExecutor.getMaxPoolSize());
        assertEquals(50, mailTaskExecutor.getQueueCapacity());
        assertEquals("campusjobs-mail-", mailTaskExecutor.getThreadNamePrefix());
        assertNotNull(asyncMailConfig.getAsyncUncaughtExceptionHandler());
    }
}
