package com.placement.config;

import com.placement.service.EmailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:smtptest;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=test",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "JWT_SECRET=test-only-insecure-secret-not-for-production-0000000000",
        "spring.mail.host=smtp.provider.example.com",
        "spring.mail.port=587",
        "spring.mail.username=smtp-user@example.com",
        "spring.mail.password=smtp-secret-token",
        "spring.mail.from=campus@example.com",
        "spring.mail.properties.mail.smtp.auth=true",
        "spring.mail.properties.mail.smtp.starttls.enable=true",
        "app.mail.enabled=true",
        "app.mail.async.core-pool-size=2",
        "app.mail.async.max-pool-size=4",
        "app.mail.async.queue-capacity=50"
})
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
