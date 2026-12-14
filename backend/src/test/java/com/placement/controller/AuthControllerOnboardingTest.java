package com.placement.controller;

import com.placement.config.AppUserDetails;
import com.placement.config.JwtUtil;
import com.placement.dto.AuthResponse;
import com.placement.dto.MobileOtpRequest;
import com.placement.entity.User;
import com.placement.repository.UserRepository;
import com.placement.security.ClientIpResolver;
import com.placement.service.AuthRateLimitService;
import com.placement.service.AuthService;
import com.placement.service.FirebaseTokenVerifier;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AuthControllerOnboardingTest {

    private static final String EMAIL = "verified@example.com";
    private static final String PHONE = "+919876543210";

    private AuthService authService;
    private UserRepository userRepository;
    private JwtUtil jwtUtil;
    private AuthController controller;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        userRepository = mock(UserRepository.class);
        FirebaseTokenVerifier firebaseTokenVerifier = mock(FirebaseTokenVerifier.class);
        AuthRateLimitService authRateLimitService = mock(AuthRateLimitService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        when(clientIpResolver.resolve(any(HttpServletRequest.class))).thenReturn("127.0.0.1");
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "test-only-insecure-secret-not-for-production-0000000000");
        ReflectionTestUtils.setField(jwtUtil, "jwtExpirationMs", 86_400_000L);
        controller = new AuthController(authService, jwtUtil, userRepository, firebaseTokenVerifier,
                authRateLimitService, clientIpResolver);
    }

    @Test
    void ordinaryAccessTokenCannotCallRestrictedOnboardingEndpoint() {
        User user = User.builder().id(42L).email(EMAIL).password("encoded")
                .role(User.Role.STUDENT).enabled(true).emailVerified(true).onboardingCompleted(false).build();
        String ordinaryToken = jwtUtil.generateToken(AppUserDetails.from(user));

        ResponseEntity<AuthResponse> response = controller.completeOnboarding(
                "Bearer " + ordinaryToken, new MobileOtpRequest(PHONE), mock(HttpServletRequest.class));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verifyNoInteractions(authService, userRepository);
    }

    @Test
    void onboardingTokenUsesSignedUserIdentityAndCannotFinishBeforeOtp() {
        User user = User.builder().id(42L).email(EMAIL).password("encoded")
                .role(User.Role.STUDENT).enabled(true).emailVerified(true).onboardingCompleted(false).build();
        when(userRepository.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(user));
        when(authService.completePhoneOnboarding(EMAIL, PHONE)).thenReturn(
                AuthResponse.builder().requiresPhoneOnboarding(true).phoneVerified(false).build());
        String restrictedToken = jwtUtil.generateOnboardingToken(EMAIL, user.getId());

        ResponseEntity<AuthResponse> response = controller.completeOnboarding(
                "Bearer " + restrictedToken, new MobileOtpRequest(PHONE), mock(HttpServletRequest.class));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(authService).completePhoneOnboarding(EMAIL, PHONE);
        verify(authService, never()).verifyPhoneOnboardingOtp(anyLong(), anyString(), anyString());
    }
}
