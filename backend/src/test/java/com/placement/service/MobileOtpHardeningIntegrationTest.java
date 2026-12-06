package com.placement.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.dto.MobileOtpRequest;
import com.placement.dto.MobileOtpVerifyRequest;
import com.placement.entity.MobileOtpToken;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import com.placement.repository.SmsDailyUsageRepository;
import com.placement.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MobileOtpHardeningIntegrationTest {

    private static final Pattern OTP_CODE_PATTERN = Pattern.compile("(\\d{6})");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthService authService;

    @Autowired
    private AuthRateLimitService authRateLimitService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private MobileOtpTokenRepository mobileOtpTokenRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private SmsDailyUsageRepository smsDailyUsageRepository;

    @MockBean
    private SmsService smsService;

    @MockBean
    private JavaMailSender mailSender;

    @MockBean
    private FirebaseTokenVerifier firebaseTokenVerifier;

    private static final AtomicInteger PHONE_SEQ = new AtomicInteger(1000);

    private String nextIndian10Digit() {
        return "987650" + PHONE_SEQ.getAndIncrement();
    }

    private String extractOtpFromMessage(String smsText) {
        Matcher matcher = OTP_CODE_PATTERN.matcher(smsText);
        assertTrue(matcher.find(), "Expected 6-digit OTP in dispatched SMS payload");
        return matcher.group(1);
    }

    @BeforeEach
    void resetState() {
        authRateLimitService.resetAll();
        loginAttemptService.resetAll();
        smsDailyUsageRepository.deleteAll();
        AuthService targetAuthService = AopTestUtils.getTargetObject(authService);
        ReflectionTestUtils.setField(targetAuthService, "dailySmsLimit", 100);
        ReflectionTestUtils.setField(targetAuthService, "dailySmsSentCount", 0);
        ReflectionTestUtils.setField(targetAuthService, "allowedCountryCodes", "+91");
        reset(smsService, mailSender);
    }

    @Test
    void formattedIndianPhoneNumbers_normalizeVerifyAndIssueJwtOnlyAfterVerification() throws Exception {
        String digits = nextIndian10Digit();
        String canonical = "+91" + digits;
        String formattedRequest = "(+91) " + digits.substring(0, 5) + "-" + digits.substring(5);
        String formattedVerify = digits.substring(0, 5) + "-" + digits.substring(5);

        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        when(smsService.sendOtp(eq(canonical), messageCaptor.capture())).thenReturn(true);

        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(formattedRequest))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.message").value("OTP has been sent to your mobile number."));

        String rawOtp = extractOtpFromMessage(messageCaptor.getValue());
        MobileOtpToken stored = mobileOtpTokenRepository
                .findTopByPhoneNumberOrderByCreatedAtDescIdDesc(canonical)
                .orElseThrow();
        assertEquals(64, stored.getOtpHash().length());
        assertNotEquals(rawOtp, stored.getOtpHash());

        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(formattedVerify, rawOtp))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("STUDENT"));

        assertTrue(userRepository.findByPhoneNumber(canonical).isPresent());
    }

    @Test
    void invalidPhonesAndDisallowedCountries_areRejectedBeforeGeneratingOrSendingOtp() throws Exception {
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest("4155552671"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.phoneNumber").exists());

        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest("+1 (415) 555-2671"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Mobile OTP is not supported for this country code."));

        verifyNoInteractions(smsService);
    }

    @Test
    void maxThreeIncorrectAttempts_exhaustsToken_andEnforcesCooldownOnNextRequest() throws Exception {
        String canonical = "+91" + nextIndian10Digit();
        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        when(smsService.sendOtp(eq(canonical), messageCaptor.capture())).thenReturn(true);

        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                .andExpect(status().isOk());

        String validOtp = extractOtpFromMessage(messageCaptor.getValue());
        String wrongOtp = validOtp.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/mobile/verify-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonical, wrongOtp))))
                    .andExpect(status().isUnauthorized());
        }

        // Even the real OTP is rejected once 3 attempts exhausted the token
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonical, validOtp))))
                .andExpect(status().isUnauthorized());

        // Cooldown must STILL be enforced even though the exhausted token is marked used=true
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void consumedOtpCannotBeReused_andDoesNotBypassCooldown() throws Exception {
        String canonical = "+91" + nextIndian10Digit();
        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        when(smsService.sendOtp(eq(canonical), messageCaptor.capture())).thenReturn(true);

        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                .andExpect(status().isOk());

        String validOtp = extractOtpFromMessage(messageCaptor.getValue());

        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonical, validOtp))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // Reusing the same OTP must be rejected
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonical, validOtp))))
                .andExpect(status().isUnauthorized());

        // Requesting another OTP immediately after consumption must hit 429 cooldown
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void expiredOtp_isRejectedWithoutIssuingJwt() throws Exception {
        String canonical = "+91" + nextIndian10Digit();
        String otp = "246810";
        mobileOtpTokenRepository.save(MobileOtpToken.builder()
                .phoneNumber(canonical)
                .otpHash(authService.hmacSha256Otp(canonical, otp))
                .expiry(LocalDateTime.now().minusMinutes(1))
                .attempts(0)
                .resendCount(0)
                .used(false)
                .build());

        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonical, otp))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void concurrentFirstOtpRequests_dispatchOnlyOneSmsAndRejectPeerWith429() throws Exception {
        String canonical = "+91" + nextIndian10Digit();
        when(smsService.sendOtp(eq(canonical), anyString())).thenReturn(true);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> requestCall = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            MvcResult res = mockMvc.perform(post("/api/auth/mobile/request-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                    .andReturn();
            return res.getResponse().getStatus();
        };

        Future<Integer> f1 = pool.submit(requestCall);
        Future<Integer> f2 = pool.submit(requestCall);

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        List<Integer> statuses = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "Exactly one request must succeed");
        assertEquals(1, statuses.stream().filter(s -> s == 429).count(), "Concurrent peer must hit cooldown 429");
        verify(smsService, times(1)).sendOtp(eq(canonical), anyString());
    }

    @Test
    void concurrentOtpVerifications_allowOnlyOneSingleUseSuccess() throws Exception {
        String canonical = "+91" + nextIndian10Digit();
        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        when(smsService.sendOtp(eq(canonical), messageCaptor.capture())).thenReturn(true);

        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                .andExpect(status().isOk());

        String validOtp = extractOtpFromMessage(messageCaptor.getValue());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> verifyCall = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            MvcResult res = mockMvc.perform(post("/api/auth/mobile/verify-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonical, validOtp))))
                    .andReturn();
            return res.getResponse().getStatus();
        };

        Future<Integer> f1 = pool.submit(verifyCall);
        Future<Integer> f2 = pool.submit(verifyCall);

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        List<Integer> statuses = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "Only one verify call may succeed");
        assertEquals(1, statuses.stream().filter(s -> s == 401).count(), "Concurrent replay must be rejected");
    }

    @Test
    void smsProviderFailure_returns503RollsBackTokenAndDoesNotConsumeDailyQuota() throws Exception {
        AuthService targetAuthService = AopTestUtils.getTargetObject(authService);
        ReflectionTestUtils.setField(targetAuthService, "dailySmsLimit", 1);
        String canonical = "+91" + nextIndian10Digit();
        when(smsService.sendOtp(eq(canonical), anyString()))
                .thenReturn(false)
                .thenReturn(true);

        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                .andExpect(status().isServiceUnavailable());

        // Failed dispatch must roll back MobileOtpToken so user is not locked in cooldown
        assertTrue(mobileOtpTokenRepository.findTopByPhoneNumberOrderByCreatedAtDescIdDesc(canonical).isEmpty());

        // Retrying succeeds because failed attempt rolled back and refunded daily quota
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                .andExpect(status().isOk());

        // Another phone now hits daily quota limit = 1
        String otherPhone = "+91" + nextIndian10Digit();
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(otherPhone))))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void syntheticPhoneEmail_cannotTriggerPasswordResetEmail() throws Exception {
        String canonical = "+91" + nextIndian10Digit();
        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        when(smsService.sendOtp(eq(canonical), messageCaptor.capture())).thenReturn(true);

        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(canonical))))
                .andExpect(status().isOk());

        String validOtp = extractOtpFromMessage(messageCaptor.getValue());
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonical, validOtp))))
                .andExpect(status().isOk());

        String syntheticEmail = "phone_" + canonical.replace("+", "") + "@phone.campusjob.local";
        long beforeTokens = passwordResetTokenRepository.count();

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + syntheticEmail + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message")
                        .value("If that email address is registered, a password reset link has been sent."));

        assertEquals(beforeTokens, passwordResetTokenRepository.count());
        verifyNoInteractions(mailSender);
    }

    @Test
    void zeroAndNegativeDailySmsLimits_failClosedWith503WithoutSavingTokensOrCallingSms() throws Exception {
        AuthService targetAuthService = AopTestUtils.getTargetObject(authService);

        String zeroPhone = "+91" + nextIndian10Digit();
        ReflectionTestUtils.setField(targetAuthService, "dailySmsLimit", 0);
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(zeroPhone))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("Mobile OTP service is currently unavailable."));
        assertTrue(mobileOtpTokenRepository.findTopByPhoneNumberOrderByCreatedAtDescIdDesc(zeroPhone).isEmpty());

        String negPhone = "+91" + nextIndian10Digit();
        ReflectionTestUtils.setField(targetAuthService, "dailySmsLimit", -5);
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(negPhone))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("Mobile OTP service is currently unavailable."));
        assertTrue(mobileOtpTokenRepository.findTopByPhoneNumberOrderByCreatedAtDescIdDesc(negPhone).isEmpty());

        verifyNoInteractions(smsService);
    }

    @Test
    void concurrentDailyQuotaBoundary_allowsExactLimitAndRejectsExcessWith429AndNoExtraTokens() throws Exception {
        AuthService targetAuthService = AopTestUtils.getTargetObject(authService);
        ReflectionTestUtils.setField(targetAuthService, "dailySmsLimit", 2);
        when(smsService.sendOtp(anyString(), anyString())).thenReturn(true);

        List<String> phones = List.of(
                "+91" + nextIndian10Digit(),
                "+91" + nextIndian10Digit(),
                "+91" + nextIndian10Digit(),
                "+91" + nextIndian10Digit()
        );

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new java.util.ArrayList<>();

        for (String phone : phones) {
            Callable<Integer> call = () -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                MvcResult res = mockMvc.perform(post("/api/auth/mobile/request-otp")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new MobileOtpRequest(phone))))
                        .andReturn();
                return res.getResponse().getStatus();
            };
            futures.add(pool.submit(call));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        List<Integer> statuses = new java.util.ArrayList<>();
        for (Future<Integer> f : futures) {
            statuses.add(f.get(15, TimeUnit.SECONDS));
        }
        pool.shutdownNow();

        assertEquals(2, statuses.stream().filter(s -> s == 200).count(), "Exactly dailySmsLimit=2 requests must pass");
        assertEquals(2, statuses.stream().filter(s -> s == 429).count(), "Excess concurrent requests must return 429");
        verify(smsService, times(2)).sendOtp(anyString(), anyString());

        long persistedTokens = phones.stream()
                .filter(p -> mobileOtpTokenRepository.findTopByPhoneNumberOrderByCreatedAtDescIdDesc(p).isPresent())
                .count();
        assertEquals(2L, persistedTokens, "Rejected quota requests must not leave OTP tokens in DB");
    }
}
