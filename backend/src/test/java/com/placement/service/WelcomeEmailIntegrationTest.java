package com.placement.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.dto.FirebaseLoginRequest;
import com.placement.dto.LoginRequest;
import com.placement.dto.RegisterRequest;
import com.placement.entity.MobileOtpToken;
import com.placement.entity.User;
import com.placement.event.UserRegisteredEvent;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.UserRepository;
import com.placement.service.FirebaseTokenVerifier.FirebaseUserData;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.frontend-url=https://campus-job-amber.vercel.app")
class WelcomeEmailIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MobileOtpTokenRepository mobileOtpTokenRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private AuthRateLimitService authRateLimitService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @MockBean
    private JavaMailSender mailSender;

    @MockBean
    private FirebaseTokenVerifier firebaseTokenVerifier;

    @SpyBean
    private EmailTemplateService emailTemplateService;

    @BeforeEach
    void setUp() {
        loginAttemptService.resetAll();
        authRateLimitService.resetAll();
        clearInvocations(mailSender, emailTemplateService, firebaseTokenVerifier);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        doNothing().when(mailSender).send(any(MimeMessage.class));
    }

    private String uniqueEmail(String prefix) {
        return prefix + System.nanoTime() + "@example.com";
    }

    private String sha256(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(64);
        for (byte b : hash) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private String extractBodyText(Object content) throws Exception {
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof jakarta.mail.Multipart mp) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < mp.getCount(); i++) {
                sb.append(extractBodyText(mp.getBodyPart(i).getContent())).append('\n');
            }
            return sb.toString();
        }
        return String.valueOf(content);
    }

    private String extractVerificationToken(MimeMessage message) throws Exception {
        String text = extractBodyText(message.getContent());
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("https://campus-job-amber\\.vercel\\.app/verify-email\\?token=([A-Za-z0-9_-]+)")
                .matcher(text);
        assertTrue(matcher.find(), "Verification email must include verification link token");
        return matcher.group(1);
    }

    @Test
    void studentRegistration_triggersExactlyOneStudentWelcomeEmailAfterVerification_andLoginDoesNot() throws Exception {
        String email = uniqueEmail("welcomestudent");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Aarav Sharma");
        register.setEmail(email);
        register.setPhoneNumber("+919876541001");
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.requiresEmailVerification").value(true));

        ArgumentCaptor<MimeMessage> verifyCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(verifyCaptor.capture());
        verify(emailTemplateService, never()).welcome(any(), any(), any());
        String rawToken = extractVerificationToken(verifyCaptor.getValue());

        clearInvocations(mailSender, emailTemplateService);

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));

        ArgumentCaptor<MimeMessage> mimeCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(mimeCaptor.capture());
        verify(emailTemplateService, times(1))
                .welcome("Aarav Sharma", "Student", "https://campus-job-amber.vercel.app/login");

        MimeMessage dispatched = mimeCaptor.getValue();
        assertEquals("Welcome to CampusJobs – Your Career Journey Starts Here!", dispatched.getSubject());
        assertEquals(email, dispatched.getAllRecipients()[0].toString());

        clearInvocations(mailSender, emailTemplateService);

        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("Password@123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Login successful"));

        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
        verify(emailTemplateService, never()).welcome(any(), any(), any());
    }

    @Test
    void recruiterRegistration_triggersExactlyOneRecruiterWelcomeEmailAfterVerification_andLoginDoesNot() throws Exception {
        String email = uniqueEmail("welcomerecruiter");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Priya Nair");
        register.setEmail(email);
        register.setPhoneNumber("+919876541002");
        register.setPassword("Password@123");
        register.setRole("RECRUITER");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RECRUITER"))
                .andExpect(jsonPath("$.requiresEmailVerification").value(true));

        ArgumentCaptor<MimeMessage> verifyCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(verifyCaptor.capture());
        verify(emailTemplateService, never()).welcome(any(), any(), any());
        String rawToken = extractVerificationToken(verifyCaptor.getValue());

        clearInvocations(mailSender, emailTemplateService);

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));

        ArgumentCaptor<MimeMessage> mimeCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(mimeCaptor.capture());
        verify(emailTemplateService, times(1))
                .welcome("Priya Nair", "Recruiter", "https://campus-job-amber.vercel.app/login");

        MimeMessage dispatched = mimeCaptor.getValue();
        assertEquals("Welcome to CampusJobs – Start Hiring Talent!", dispatched.getSubject());
        assertEquals(email, dispatched.getAllRecipients()[0].toString());

        clearInvocations(mailSender, emailTemplateService);

        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("Password@123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk());

        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
        verify(emailTemplateService, never()).welcome(any(), any(), any());
    }

    @Test
    void firstTimeGoogleSignIn_triggersStudentWelcomeEmail_andSubsequentGoogleLoginDoesNot() throws Exception {
        String email = uniqueEmail("googleuser");
        when(firebaseTokenVerifier.verifyToken("google-id-token"))
                .thenReturn(new FirebaseUserData("uid-123", email, "Meera Joshi", true));

        FirebaseLoginRequest request = new FirebaseLoginRequest();
        request.setIdToken("google-id-token");

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STUDENT"));

        ArgumentCaptor<MimeMessage> mimeCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(mimeCaptor.capture());
        verify(emailTemplateService, times(1))
                .welcome("Meera Joshi", "Student", "https://campus-job-amber.vercel.app/login");
        assertEquals("Welcome to CampusJobs – Your Career Journey Starts Here!", mimeCaptor.getValue().getSubject());

        clearInvocations(mailSender, emailTemplateService);

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STUDENT"));

        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
        verify(emailTemplateService, never()).welcome(any(), any(), any());
    }

    @Test
    void failedAndDuplicateRegistrations_doNotTriggerWelcomeEmails() throws Exception {
        RegisterRequest invalid = new RegisterRequest();
        invalid.setFullName("Invalid User");
        invalid.setEmail(uniqueEmail("invalid"));
        invalid.setPhoneNumber("+919876541003");
        invalid.setPassword("weak");
        invalid.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());

        verify(mailSender, after(200).never()).send(any(MimeMessage.class));

        String email = uniqueEmail("dupuser");
        RegisterRequest valid = new RegisterRequest();
        valid.setFullName("First User");
        valid.setEmail(email);
        valid.setPhoneNumber("+919876541004");
        valid.setPassword("Password@123");
        valid.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isOk());

        verify(mailSender, timeout(3000).times(1)).send(any(MimeMessage.class));
        clearInvocations(mailSender, emailTemplateService);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isBadRequest());

        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
        verify(emailTemplateService, never()).welcome(any(), any(), any());
    }

    @Test
    void transactionRollback_doesNotTriggerAfterCommitWelcomeEmail() {
        String email = uniqueEmail("rollback");
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Rollback Student");
        request.setEmail(email);
        request.setPhoneNumber("+919876541005");
        request.setPassword("Password@123");
        request.setRole("STUDENT");

        transactionTemplate.executeWithoutResult(status -> {
            authService.register(request);
            eventPublisher.publishEvent(new UserRegisteredEvent(999L, email, "Rollback Student", User.Role.STUDENT));
            status.setRollbackOnly();
        });

        assertFalse(userRepository.existsByEmail(email));
        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
        verify(emailTemplateService, never()).welcome(any(), any(), any());
    }

    @Test
    void smtpFailureAfterCommit_preservesCreatedAccount_andLogsSanitizedFailureSafely() throws Exception {
        doThrow(new MailSendException("Simulated SMTP connection failure"))
                .when(mailSender).send(any(MimeMessage.class));

        Logger emailLogger = (Logger) LoggerFactory.getLogger(EmailService.class);
        Logger listenerLogger = (Logger) LoggerFactory.getLogger(EmailVerificationEventListener.class);
        ListAppender<ILoggingEvent> emailAppender = new ListAppender<>();
        ListAppender<ILoggingEvent> listenerAppender = new ListAppender<>();
        emailAppender.start();
        listenerAppender.start();
        emailLogger.addAppender(emailAppender);
        listenerLogger.addAppender(listenerAppender);

        try {
            String email = uniqueEmail("smtpfail");
            RegisterRequest request = new RegisterRequest();
            request.setFullName("Resilient Student");
            request.setEmail(email);
            request.setPhoneNumber("+919876541006");
            request.setPassword("Password@123");
            request.setRole("STUDENT");

            mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.requiresEmailVerification").value(true));

            assertTrue(userRepository.existsByEmail(email));
            verify(mailSender, timeout(3000).times(1)).send(any(MimeMessage.class));

            // Allow async future whenComplete callback to record failure log cleanly
            verify(emailTemplateService, timeout(3000).times(1))
                    .emailVerification(eq("Resilient Student"), any(), anyInt());
            Thread.sleep(150);

            String combinedLogs = emailAppender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b)
                    + listenerAppender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);

            assertTrue(combinedLogs.contains("SEND_FAILED"));
            assertTrue(combinedLogs.contains("sm***@example.com"));
            assertFalse(combinedLogs.contains(email));
            assertFalse(combinedLogs.contains("Password@123"));
        } finally {
            emailLogger.detachAppender(emailAppender);
            listenerLogger.detachAppender(listenerAppender);
        }
    }

    @Test
    void syntheticPhoneOtpAccount_doesNotReceiveWelcomeEmail() throws Exception {
        String phone = "+919876543299";
        mobileOtpTokenRepository.save(MobileOtpToken.builder()
                .phoneNumber(phone)
                .otpHash(authService.hmacSha256Otp(phone, "123456"))
                .expiry(LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .resendCount(0)
                .used(false)
                .build());

        var response = authService.verifyMobileOtp(phone, "123456");

        assertEquals("STUDENT", response.getRole());
        assertTrue(userRepository.existsByEmail("phone_919876543299@phone.campusjob.local"));
        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
        verify(mailSender, after(100).never()).send(any(SimpleMailMessage.class));
        verify(emailTemplateService, never()).welcome(any(), any(), any());
    }
}
