package com.placement.service;

import com.placement.config.AppUserDetails;
import com.placement.config.JwtUtil;
import com.placement.dto.AuthResponse;
import com.placement.dto.LoginRequest;
import com.placement.entity.MobileOtpToken;
import com.placement.entity.User;
import com.placement.exception.PhoneAlreadyRegisteredException;
import com.placement.repository.EmailVerificationTokenRepository;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import com.placement.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServicePhoneOnboardingTest {

    private static final String PHONE = "+919876543210";
    private static final String OTP = "123456";

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private LoginAttemptService loginAttemptService;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private EmailService emailService;
    @Mock private MobileOtpTokenRepository mobileOtpTokenRepository;
    @Mock private SmsService smsService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private EmailVerificationTokenRepository emailVerificationTokenRepository;

    private JwtUtil jwtUtil;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "test-only-insecure-secret-not-for-production-0000000000");
        ReflectionTestUtils.setField(jwtUtil, "jwtExpirationMs", 86_400_000L);
        authService = new AuthService(userRepository, passwordEncoder, authenticationManager, jwtUtil,
                loginAttemptService, passwordResetTokenRepository, emailService, mobileOtpTokenRepository,
                smsService, eventPublisher, emailVerificationTokenRepository);
        ReflectionTestUtils.setField(authService, "otpHashSecret", "unit-test-otp-secret");
        ReflectionTestUtils.setField(authService, "dailySmsLimit", 10);
        authService.setClock(Clock.fixed(Instant.parse("2026-01-15T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void requestingOnboardingOtpKeepsPhoneUnverifiedAndOnboardingIncomplete() {
        User user = onboardingUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.empty());
        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(PHONE)).thenReturn(List.of());
        when(smsService.sendOtp(eq(PHONE), anyString())).thenReturn(true);

        AuthResponse response = authService.completePhoneOnboarding(user.getEmail(), PHONE);

        ArgumentCaptor<MobileOtpToken> tokenCaptor = ArgumentCaptor.forClass(MobileOtpToken.class);
        verify(mobileOtpTokenRepository).save(tokenCaptor.capture());
        assertEquals(MobileOtpToken.PURPOSE_PHONE_ONBOARDING, tokenCaptor.getValue().getPurpose());
        assertEquals(user.getId(), tokenCaptor.getValue().getUserId());
        assertEquals(PHONE, user.getPendingPhoneNumber());
        assertNull(user.getPhoneNumber());
        assertFalse(user.isPhoneVerified());
        assertTrue(user.isPhoneOnboardingRequired());
        assertTrue(response.getRequiresPhoneOnboarding());
        assertFalse(response.getPhoneVerified());
        assertNull(response.getToken());
    }

    @Test
    void formattedIndianPhoneIsNormalizedAndUnsupportedCountryIsRejected() {
        User user = onboardingUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.empty());
        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(PHONE)).thenReturn(List.of());
        when(smsService.sendOtp(eq(PHONE), anyString())).thenReturn(true);

        authService.completePhoneOnboarding(user.getEmail(), "(+91) 98765-43210");

        assertEquals(PHONE, user.getPendingPhoneNumber());
        verify(smsService).sendOtp(eq(PHONE), anyString());
        assertThrows(IllegalArgumentException.class,
                () -> authService.completePhoneOnboarding(user.getEmail(), "+14155552671"));
    }

    @Test
    void onlyCorrectOnboardingOtpCompletesSetupAndIssuesNormalJwt() {
        User user = onboardingUser();
        user.setPendingPhoneNumber(PHONE);
        MobileOtpToken token = onboardingOtp(user);
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(PHONE)).thenReturn(List.of(token));
        when(mobileOtpTokenRepository.consumeValidOtp(eq(token.getId()), eq(5), any(LocalDateTime.class))).thenReturn(1);
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.empty());

        AuthResponse response = authService.verifyPhoneOnboardingOtp(user.getId(), PHONE, OTP);

        assertEquals(PHONE, user.getPhoneNumber());
        assertNull(user.getPendingPhoneNumber());
        assertTrue(user.isPhoneVerified());
        assertFalse(user.isPhoneOnboardingRequired());
        assertTrue(response.getPhoneVerified());
        assertFalse(response.getRequiresPhoneOnboarding());
        assertNotNull(response.getToken());
        assertTrue(jwtUtil.validateToken(response.getToken(), AppUserDetails.from(user)));
    }

    @Test
    void incorrectOnboardingOtpDoesNotCompleteSetup() {
        User user = onboardingUser();
        user.setPendingPhoneNumber(PHONE);
        MobileOtpToken token = onboardingOtp(user);
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(PHONE)).thenReturn(List.of(token));

        assertThrows(IllegalArgumentException.class,
                () -> authService.verifyPhoneOnboardingOtp(user.getId(), PHONE, "654321"));

        verify(mobileOtpTokenRepository).incrementFailedAttempts(token.getId(), 5);
        assertFalse(user.isPhoneVerified());
        assertTrue(user.isPhoneOnboardingRequired());
        verify(userRepository, never()).save(user);
    }

    @Test
    void duplicateVerifiedPhoneIsRejectedBeforeSendingOnboardingOtp() {
        User user = onboardingUser();
        User other = User.builder().id(99L).email("owner@example.com").password("encoded")
                .role(User.Role.STUDENT).enabled(true).phoneNumber(PHONE).phoneVerified(true).build();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.of(other));

        assertThrows(PhoneAlreadyRegisteredException.class,
                () -> authService.completePhoneOnboarding(user.getEmail(), PHONE));

        verifyNoInteractions(smsService);
        assertNull(user.getPendingPhoneNumber());
        assertFalse(user.isPhoneVerified());
    }

    @Test
    void passwordLoginReturnsRestrictedTokenUntilPhoneIsVerified() {
        User user = onboardingUser();
        LoginRequest request = new LoginRequest();
        request.setEmail(user.getEmail());
        request.setPassword("password");
        when(authenticationManager.authenticate(any())).thenReturn(
                new UsernamePasswordAuthenticationToken(user.getEmail(), "password"));
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(request);

        assertNull(response.getToken());
        assertTrue(jwtUtil.validateOnboardingToken(response.getOnboardingToken(), user.getEmail()));
        assertEquals(user.getId(), jwtUtil.extractOnboardingUserId(response.getOnboardingToken()));
    }

    @Test
    void firstTimeGoogleUserGetsRestrictedTokenButLegacyGoogleUserGetsNormalToken() {
        User newUser = User.builder().id(43L).email("new@example.com").password("encoded")
                .role(User.Role.STUDENT).enabled(true).emailVerified(true).onboardingCompleted(false).build();
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenReturn(newUser);

        AuthResponse firstTime = authService.processOAuthPostLogin(
                "new@example.com", "New Student", "firebase-user", "FIREBASE");

        assertNull(firstTime.getToken());
        assertTrue(jwtUtil.validateOnboardingToken(firstTime.getOnboardingToken(), newUser.getEmail()));

        User legacyUser = User.builder().id(44L).email("legacy@example.com").password("encoded")
                .role(User.Role.STUDENT).enabled(true).emailVerified(true).onboardingCompleted(null).build();
        when(userRepository.findByEmail("legacy@example.com")).thenReturn(Optional.of(legacyUser));

        AuthResponse legacy = authService.processOAuthPostLogin(
                "legacy@example.com", "Legacy Student", "firebase-legacy", "FIREBASE");

        assertNull(legacy.getOnboardingToken());
        assertNotNull(legacy.getToken());
        assertTrue(jwtUtil.validateToken(legacy.getToken(), AppUserDetails.from(legacyUser)));
    }

    private User onboardingUser() {
        return User.builder().id(42L).email("verified@example.com").password("encoded")
                .role(User.Role.STUDENT).enabled(true).emailVerified(true)
                .onboardingCompleted(false).phoneVerified(false).build();
    }

    private MobileOtpToken onboardingOtp(User user) {
        return MobileOtpToken.builder().id(7L).phoneNumber(PHONE).userId(user.getId())
                .purpose(MobileOtpToken.PURPOSE_PHONE_ONBOARDING)
                .otpHash(authService.hmacSha256Otp(PHONE, OTP))
                .expiry(LocalDateTime.now(Clock.fixed(Instant.parse("2026-01-15T12:00:00Z"), ZoneOffset.UTC))
                        .plusMinutes(5))
                .build();
    }
}
