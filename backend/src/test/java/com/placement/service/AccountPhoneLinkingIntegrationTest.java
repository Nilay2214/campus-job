package com.placement.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.config.AppUserDetails;
import com.placement.config.JwtUtil;
import com.placement.dto.MobileOtpRequest;
import com.placement.dto.MobileOtpVerifyRequest;
import com.placement.entity.MobileOtpToken;
import com.placement.entity.User;
import com.placement.repository.MobileOtpTokenRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccountPhoneLinkingIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(300_000_000L);
    private static final Pattern OTP_PATTERN = Pattern.compile("(\\d{6})");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MobileOtpTokenRepository mobileOtpTokenRepository;

    @Autowired
    private SmsDailyUsageRepository smsDailyUsageRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private AuthService authService;

    @Autowired
    private AuthRateLimitService authRateLimitService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @MockBean
    private SmsService smsService;

    @MockBean
    private JavaMailSender mailSender;

    @BeforeEach
    void resetState() {
        authRateLimitService.resetAll();
        loginAttemptService.resetAll();
        smsDailyUsageRepository.deleteAll();
        AuthService target = AopTestUtils.getTargetObject(authService);
        ReflectionTestUtils.setField(target, "dailySmsLimit", 100);
        ReflectionTestUtils.setField(target, "dailySmsSentCount", 0);
        ReflectionTestUtils.setField(target, "allowedCountryCodes", "+91");
        reset(smsService);
        when(smsService.isDispatchAvailable()).thenReturn(true);
    }

    private String nextPhone() {
        return "+919" + String.format("%09d", SEQ.getAndIncrement() % 1_000_000_000L);
    }

    private String uniqueEmail(String prefix) {
        return prefix + SEQ.getAndIncrement() + "@example.com";
    }

    private String extractOtp(String smsBody) {
        Matcher m = OTP_PATTERN.matcher(smsBody);
        assertTrue(m.find());
        return m.group(1);
    }

    @Test
    void authenticatedRecruiterCanVerifyAndLinkPhone_preservingRecruiterRoleWithoutDuplicateAccount() throws Exception {
        String email = uniqueEmail("link_recruiter");
        User recruiter = userRepository.save(User.builder()
                .email(email)
                .fullName("Link Recruiter")
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.RECRUITER)
                .enabled(true)
                .emailVerified(true)
                .onboardingCompleted(true)
                .build());
        String jwt = jwtUtil.generateToken(AppUserDetails.from(recruiter));

        String canonicalPhone = nextPhone();
        String formattedPhone = canonicalPhone.substring(0, 3) + " " + canonicalPhone.substring(3, 8) + "-" + canonicalPhone.substring(8);

        ArgumentCaptor<String> smsCaptor = ArgumentCaptor.forClass(String.class);
        when(smsService.sendOtp(eq(canonicalPhone), smsCaptor.capture())).thenReturn(true);

        long userCountBefore = userRepository.count();

        mockMvc.perform(post("/api/auth/account/phone/request-otp")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(formattedPhone))))
                .andExpect(status().isOk());

        String otp = extractOtp(smsCaptor.getValue());

        // Linking OTP cannot be abused via the public LOGIN endpoint
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonicalPhone, otp))))
                .andExpect(status().isUnauthorized());

        // Another user cannot steal or verify User A's linking OTP
        User otherUser = userRepository.save(User.builder()
                .email(uniqueEmail("other_user"))
                .fullName("Other User")
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .onboardingCompleted(true)
                .build());
        String otherJwt = jwtUtil.generateToken(AppUserDetails.from(otherUser));

        mockMvc.perform(post("/api/auth/account/phone/verify-otp")
                        .header("Authorization", "Bearer " + otherJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(canonicalPhone, otp))))
                .andExpect(status().isUnauthorized());

        // Owner verifies with matching phone + OTP -> promoted atomically, role stays RECRUITER, no duplicate account
        mockMvc.perform(post("/api/auth/account/phone/verify-otp")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpVerifyRequest(formattedPhone, otp))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RECRUITER"))
                .andExpect(jsonPath("$.phoneVerified").value(true))
                .andExpect(jsonPath("$.phoneNumber").value(canonicalPhone));

        User updated = userRepository.findById(recruiter.getId()).orElseThrow();
        assertEquals(User.Role.RECRUITER, updated.getRole());
        assertEquals(canonicalPhone, updated.getPhoneNumber());
        assertNull(updated.getPendingPhoneNumber());
        assertTrue(updated.isPhoneVerified());
        assertEquals(userCountBefore + 1, userRepository.count(), "Phone linking must never duplicate the user account");
    }

    @Test
    void cannotLinkNumberVerifiedOnAnotherAccount_andFailedLinkingPreservesExistingVerifiedNumber() throws Exception {
        String existingVerified = nextPhone();
        userRepository.save(User.builder()
                .email(uniqueEmail("owner"))
                .phoneNumber(existingVerified)
                .phoneVerified(true)
                .fullName("Owner")
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .onboardingCompleted(true)
                .build());

        String originalPhone = nextPhone();
        User caller = userRepository.save(User.builder()
                .email(uniqueEmail("caller"))
                .phoneNumber(originalPhone)
                .phoneVerified(true)
                .fullName("Caller")
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .onboardingCompleted(true)
                .build());
        String callerJwt = jwtUtil.generateToken(AppUserDetails.from(caller));

        // Attempting to claim another user's verified phone -> 409 Conflict
        mockMvc.perform(post("/api/auth/account/phone/request-otp")
                        .header("Authorization", "Bearer " + callerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(existingVerified))))
                .andExpect(status().isConflict());

        // Attempting to link a new number when SMS fails -> 503 and original verified number stays intact
        String newPhone = nextPhone();
        when(smsService.sendOtp(eq(newPhone), anyString())).thenReturn(false);

        mockMvc.perform(post("/api/auth/account/phone/request-otp")
                        .header("Authorization", "Bearer " + callerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(newPhone))))
                .andExpect(status().isServiceUnavailable());

        User reloaded = userRepository.findById(caller.getId()).orElseThrow();
        assertEquals(originalPhone, reloaded.getPhoneNumber());
        assertTrue(reloaded.isPhoneVerified());
        assertTrue(mobileOtpTokenRepository.findTopByPhoneNumberOrderByCreatedAtDescIdDesc(newPhone).isEmpty());
    }
}
