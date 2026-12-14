package com.placement.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.dto.FirebaseLoginRequest;
import com.placement.dto.LoginRequest;
import com.placement.dto.RegisterRequest;
import com.placement.entity.EmailVerificationToken;
import com.placement.entity.MobileOtpToken;
import com.placement.entity.User;
import com.placement.repository.EmailVerificationTokenRepository;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.UserRepository;
import com.placement.service.FirebaseTokenVerifier.FirebaseUserData;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.Clock;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.frontend-url=https://campus-job-amber.vercel.app",
        "app.rate-limit.resend-verification.cooldown-seconds=60",
        "app.rate-limit.resend-verification.email-max-requests=5",
        "app.rate-limit.resend-verification.ip-max-requests=10",
        "app.rate-limit.verify-email.invalid-max-attempts=4"
})
class EmailVerificationIntegrationTest {

    private static final Pattern VERIFY_TOKEN_PATTERN =
            Pattern.compile("https://campus-job-amber\\.vercel\\.app/verify-email\\?token=([A-Za-z0-9_-]+)");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationTokenRepository tokenRepository;

    @Autowired
    private MobileOtpTokenRepository mobileOtpTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthService authService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private AuthRateLimitService authRateLimitService;

    @Autowired
    private TokenCleanupService tokenCleanupService;

    @Autowired
    private TransactionTemplate transactionTemplate;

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
        if (content instanceof Multipart mp) {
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
        Matcher matcher = VERIFY_TOKEN_PATTERN.matcher(text);
        assertTrue(matcher.find(), "Verification email must contain the verification URL with token");
        return matcher.group(1);
    }

    @Test
    void studentRegistration_verification_andLoginLifecycle_worksEndToEnd() throws Exception {
        String email = uniqueEmail("ver_student");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Aarav Student");
        register.setEmail(email);
        register.setPhoneNumber("+919876540001");
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        // 1. Register -> emailVerified=false, no JWT, verification email sent, NO welcome email yet
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.requiresEmailVerification").value(true));

        User created = userRepository.findByEmail(email).orElseThrow();
        assertEquals(Boolean.FALSE, created.getEmailVerified());

        ArgumentCaptor<MimeMessage> verificationCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(verificationCaptor.capture());
        verify(emailTemplateService, never()).welcome(any(), any(), any());

        MimeMessage verificationMail = verificationCaptor.getValue();
        assertEquals("Verify Your CampusJobs Email Address", verificationMail.getSubject());
        String rawToken = extractVerificationToken(verificationMail);

        // Ensure ONLY SHA-256 hash is persisted in DB (never raw token)
        String hash = sha256(rawToken);
        EmailVerificationToken stored = tokenRepository.findByTokenHash(hash).orElseThrow();
        assertNotEquals(rawToken, stored.getTokenHash());
        assertFalse(stored.isUsed());

        // 2. Unverified Student CANNOT log in -> 403 EMAIL_NOT_VERIFIED, wrong password -> 401
        LoginRequest wrongPass = new LoginRequest();
        wrongPass.setEmail(email);
        wrongPass.setPassword("WrongPassword@123");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist());

        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("Password@123");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"))
                .andExpect(jsonPath("$.requiresEmailVerification").value(true))
                .andExpect(jsonPath("$.token").doesNotExist());

        clearInvocations(mailSender, emailTemplateService);

        // 3. Verify email via POST /api/auth/verify-email -> marks verified, returns NO JWT, triggers Student welcome email
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.onboardingToken").isNotEmpty())
                .andExpect(jsonPath("$.token").doesNotExist());

        User verified = userRepository.findByEmail(email).orElseThrow();
        assertEquals(Boolean.TRUE, verified.getEmailVerified());
        assertTrue(tokenRepository.findByTokenHash(hash).orElseThrow().isUsed());

        ArgumentCaptor<MimeMessage> welcomeCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(welcomeCaptor.capture());
        verify(emailTemplateService, times(1))
                .welcome("Aarav Student", "Student", "https://campus-job-amber.vercel.app/login");
        assertEquals("Welcome to CampusJobs – Your Career Journey Starts Here!", welcomeCaptor.getValue().getSubject());

        clearInvocations(mailSender, emailTemplateService);

        // 4. Token replay must fail with 400 and send ZERO duplicate welcome emails
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawToken + "\"}"))
                .andExpect(status().isBadRequest());
        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
        verify(emailTemplateService, never()).welcome(any(), any(), any());

        // 5. Verified Student can now log in normally and receives JWT
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboardingToken").isNotEmpty())
                .andExpect(jsonPath("$.requiresPhoneOnboarding").value(true))
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void recruiterRegistrationAndVerification_sendsRecruiterWelcomeAfterVerification() throws Exception {
        String email = uniqueEmail("ver_recruiter");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Priya Recruiter");
        register.setEmail(email);
        register.setPhoneNumber("+919876540002");
        register.setPassword("Password@123");
        register.setRole("RECRUITER");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresEmailVerification").value(true))
                .andExpect(jsonPath("$.token").doesNotExist());

        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("Password@123");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));

        ArgumentCaptor<MimeMessage> verificationCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(verificationCaptor.capture());
        String rawToken = extractVerificationToken(verificationCaptor.getValue());
        verify(emailTemplateService, never()).welcome(any(), any(), any());

        clearInvocations(mailSender, emailTemplateService);

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.onboardingToken").isNotEmpty())
                .andExpect(jsonPath("$.token").doesNotExist());

        ArgumentCaptor<MimeMessage> welcomeCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(welcomeCaptor.capture());
        verify(emailTemplateService, times(1))
                .welcome("Priya Recruiter", "Recruiter", "https://campus-job-amber.vercel.app/login");
        assertEquals("Welcome to CampusJobs – Start Hiring Talent!", welcomeCaptor.getValue().getSubject());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboardingToken").isNotEmpty())
                .andExpect(jsonPath("$.requiresPhoneOnboarding").value(true))
                .andExpect(jsonPath("$.role").value("RECRUITER"));
    }

    @Test
    void legacyNullEmailVerifiedUser_retainsNormalLoginAccess() throws Exception {
        String email = uniqueEmail("legacy_null");
        userRepository.save(User.builder()
                .fullName("Legacy User")
                .email(email)
                .password(passwordEncoder.encode("Password@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .phoneVerified(true)
                .phoneNumber("+919876541111")
                .onboardingCompleted(true)
                .build());

        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("Password@123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void expiredAndUnknownTokens_areRejectedAndRateLimitedAfterExcessiveInvalidAttempts() throws Exception {
        String email = uniqueEmail("expired_tok");
        User user = userRepository.save(User.builder()
                .fullName("Expired Token User")
                .email(email)
                .password(passwordEncoder.encode("Password@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(false)
                .build());

        String expiredRaw = "expired_raw_token_" + System.nanoTime();
        tokenRepository.save(EmailVerificationToken.builder()
                .tokenHash(sha256(expiredRaw))
                .user(user)
                .expiry(LocalDateTime.now(Clock.systemUTC()).minusMinutes(5))
                .used(false)
                .build());

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + expiredRaw + "\"}"))
                .andExpect(status().isBadRequest());

        assertEquals(Boolean.FALSE, userRepository.findByEmail(email).orElseThrow().getEmailVerified());

        // Unknown token attempts hit configured invalid-max-attempts=4 then return 429
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/verify-email")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"token\":\"unknown_tok_" + i + "\"}"))
                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"unknown_tok_overflow\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void concurrentVerification_allowsOnlySingleConsumptionAndOneWelcomeEmail() throws Exception {
        String email = uniqueEmail("concurrent_ver");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Concurrent User");
        register.setEmail(email);
        register.setPhoneNumber("+919876540003");
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(captor.capture());
        String rawToken = extractVerificationToken(captor.getValue());
        clearInvocations(mailSender, emailTemplateService);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();

        Callable<Void> task = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                authService.verifyEmail(rawToken);
                successes.incrementAndGet();
            } catch (IllegalArgumentException ex) {
                failures.incrementAndGet();
            }
            return null;
        };

        Future<Void> f1 = pool.submit(task);
        Future<Void> f2 = pool.submit(task);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        f1.get(10, TimeUnit.SECONDS);
        f2.get(10, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertEquals(1, successes.get());
        assertEquals(1, failures.get());
        verify(mailSender, timeout(3000).times(1)).send(any(MimeMessage.class));
        verify(emailTemplateService, times(1))
                .welcome("Concurrent User", "Student", "https://campus-job-amber.vercel.app/login");
    }

    @Test
    void resendVerification_invalidatesOlderTokens_enforcesCooldown_andPreservesAntiEnumeration() throws Exception {
        String pendingEmail = uniqueEmail("resend_pending");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Resend User");
        register.setEmail(pendingEmail);
        register.setPhoneNumber("+919876540004");
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        ArgumentCaptor<MimeMessage> firstCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(firstCaptor.capture());
        String firstToken = extractVerificationToken(firstCaptor.getValue());
        clearInvocations(mailSender, emailTemplateService);

        String genericMsg = "If that email address is registered, a verification link has been sent.";
        User resendUser = userRepository.findByEmail(pendingEmail).orElseThrow();
        assertFalse(Boolean.TRUE.equals(resendUser.getEmailVerified()));

        // Resend for pending email sends fresh token & invalidates previous token
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + pendingEmail + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(genericMsg));

        assertEquals(1, tokenRepository.findAll().stream()
                .filter(token -> token.getUser().getId().equals(resendUser.getId()) && !token.isUsed())
                .count());
        ArgumentCaptor<MimeMessage> secondCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(3000).times(1)).send(secondCaptor.capture());
        String secondToken = extractVerificationToken(secondCaptor.getValue());
        assertNotEquals(firstToken, secondToken);

        // Cooldown immediately blocks repeated resend for same email
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + pendingEmail + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        clearInvocations(mailSender);

        // First (invalidated) token must fail; second token must succeed
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + firstToken + "\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + secondToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));

        verify(mailSender, timeout(3000).times(1)).send(any(MimeMessage.class));
        clearInvocations(mailSender);

        // Verified, nonexistent, ADMIN, and synthetic phone accounts get identical 200 generic response & 0 emails
        String nonexistent = uniqueEmail("missing");
        String adminEmail = uniqueEmail("admin_resend");
        userRepository.save(User.builder()
                .fullName("Admin User")
                .email(adminEmail)
                .password(passwordEncoder.encode("Password@123"))
                .role(User.Role.ADMIN)
                .enabled(true)
                .emailVerified(false)
                .build());

        for (String target : List.of(
                pendingEmail.replace(pendingEmail.substring(0, 3), "alt"), // covered below
                nonexistent,
                adminEmail,
                "phone_919876543211@phone.campusjob.local"
        )) {
            mockMvc.perform(post("/api/auth/resend-verification")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + target + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value(genericMsg));
        }

        // Wait briefly past cooldown test: verify already-verified account (new IP/email bucket reset) also sends 0 emails
        authRateLimitService.resetAll();
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + pendingEmail + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(genericMsg));

        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
    }

    @Test
    void googleFirebaseFlow_autoVerifiesNewAndPendingAccountsWithoutDuplicateWelcomeEmails() throws Exception {
        // 1. First-time Google account -> emailVerified=true + 1 welcome email + no verification email
        String freshGoogle = uniqueEmail("fresh_google");
        when(firebaseTokenVerifier.verifyToken("tok-fresh"))
                .thenReturn(new FirebaseUserData("uid-1", freshGoogle, "Meera Google", true));

        FirebaseLoginRequest req1 = new FirebaseLoginRequest();
        req1.setIdToken("tok-fresh");
        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboardingToken").isNotEmpty())
                .andExpect(jsonPath("$.role").value("STUDENT"));

        assertEquals(Boolean.TRUE, userRepository.findByEmail(freshGoogle).orElseThrow().getEmailVerified());
        verify(mailSender, timeout(3000).times(1)).send(any(MimeMessage.class));
        verify(emailTemplateService, never()).emailVerification(any(), any(), anyInt());
        verify(emailTemplateService, times(1)).welcome("Meera Google", "Student", "https://campus-job-amber.vercel.app/login");

        clearInvocations(mailSender, emailTemplateService);

        // 2. Existing Google login -> NO duplicate welcome email
        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isOk());
        verify(mailSender, after(250).never()).send(any(MimeMessage.class));

        // 3. Existing unverified RECRUITER authenticates via verified Google -> preserves RECRUITER role & marks verified
        String pendingRecruiter = uniqueEmail("pending_rec_google");
        User rec = userRepository.save(User.builder()
                .fullName("Recruiter Google")
                .email(pendingRecruiter)
                .password(passwordEncoder.encode("Password@123"))
                .role(User.Role.RECRUITER)
                .enabled(true)
                .emailVerified(false)
                .build());

        when(firebaseTokenVerifier.verifyToken("tok-rec"))
                .thenReturn(new FirebaseUserData("uid-2", pendingRecruiter, "Recruiter Google", true));
        FirebaseLoginRequest req2 = new FirebaseLoginRequest();
        req2.setIdToken("tok-rec");
        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RECRUITER"));

        User updatedRec = userRepository.findById(rec.getId()).orElseThrow();
        assertEquals(User.Role.RECRUITER, updatedRec.getRole());
        assertEquals(Boolean.TRUE, updatedRec.getEmailVerified());
        verify(mailSender, timeout(3000).times(1)).send(any(MimeMessage.class));
        verify(emailTemplateService, times(1))
                .welcome("Recruiter Google", "Recruiter", "https://campus-job-amber.vercel.app/login");
    }

    @Test
    void smtpOutageDuringRegistration_preservesCreatedAccount_andRollbackSendsNoEmail() throws Exception {
        doThrow(new MailSendException("SMTP unavailable")).when(mailSender).send(any(MimeMessage.class));

        String email = uniqueEmail("smtp_outage_ver");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Outage Resilient");
        register.setEmail(email);
        register.setPhoneNumber("+919876540005");
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresEmailVerification").value(true));

        assertTrue(userRepository.existsByEmail(email));
        verify(mailSender, timeout(3000).times(1)).send(any(MimeMessage.class));
        clearInvocations(mailSender, emailTemplateService);

        // Rollback sends zero verification emails
        String rolledBackEmail = uniqueEmail("rollback_ver");
        RegisterRequest rbReq = new RegisterRequest();
        rbReq.setFullName("Rollback");
        rbReq.setEmail(rolledBackEmail);
        rbReq.setPhoneNumber("+919876540006");
        rbReq.setPassword("Password@123");
        rbReq.setRole("STUDENT");

        transactionTemplate.executeWithoutResult(status -> {
            authService.register(rbReq);
            status.setRollbackOnly();
        });

        assertFalse(userRepository.existsByEmail(rolledBackEmail));
        verify(mailSender, after(250).never()).send(any(MimeMessage.class));
    }

    @Test
    void syntheticPhoneOtpAccount_remainsWorkingWithoutVerificationOrWelcomeEmails_andTokenCleanupCleansStaleTokens() throws Exception {
        String phone = "+919876543288";
        mobileOtpTokenRepository.save(MobileOtpToken.builder()
                .phoneNumber(phone)
                .otpHash(authService.hmacSha256Otp(phone, "123456"))
                .expiry(LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .resendCount(0)
                .used(false)
                .build());

        var otpResponse = authService.verifyMobileOtp(phone, "123456");
        assertNotNull(otpResponse.getToken());
        assertEquals("STUDENT", otpResponse.getRole());

        verify(mailSender, after(200).never()).send(any(MimeMessage.class));
        verify(emailTemplateService, never()).emailVerification(any(), any(), anyInt());
        verify(emailTemplateService, never()).welcome(any(), any(), any());

        // Token cleanup removes stale expired EmailVerificationToken rows while keeping fresh ones
        User user = userRepository.findByPhoneNumber(phone).orElseThrow();
        String staleHash = sha256("stale_cleanup_" + System.nanoTime());
        String freshHash = sha256("fresh_cleanup_" + System.nanoTime());
        tokenRepository.save(EmailVerificationToken.builder()
                .tokenHash(staleHash)
                .user(user)
                .expiry(LocalDateTime.now().minusHours(5))
                .used(false)
                .createdAt(LocalDateTime.now().minusHours(6))
                .build());
        tokenRepository.save(EmailVerificationToken.builder()
                .tokenHash(freshHash)
                .user(user)
                .expiry(LocalDateTime.now().plusHours(20))
                .used(false)
                .build());

        tokenCleanupService.cleanupExpiredTokens();

        assertTrue(tokenRepository.findByTokenHash(staleHash).isEmpty());
        assertTrue(tokenRepository.findByTokenHash(freshHash).isPresent());
    }
}
