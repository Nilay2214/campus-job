package com.placement;

import com.placement.config.JwtUtil;
import com.placement.dto.LoginRequest;
import com.placement.dto.RegisterRequest;
import com.placement.entity.User;
import com.placement.repository.EmailVerificationTokenRepository;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import com.placement.service.EmailService;
import com.placement.service.LoginAttemptService;
import com.placement.service.SmsService;
import org.springframework.context.ApplicationEventPublisher;
import com.placement.repository.UserRepository;
import com.placement.service.AuthService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private LoginAttemptService loginAttemptService;

    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private MobileOtpTokenRepository mobileOtpTokenRepository;

    @Mock
    private SmsService smsService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private EmailVerificationTokenRepository emailVerificationTokenRepository;

    @InjectMocks
    private AuthService authService;

    @Test
    void registerShouldCreateToken() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("student@example.com");
        request.setPassword("password123");
        request.setRole("STUDENT");

        when(loginAttemptService.isRegistrationAllowed(any())).thenReturn(true);
        when(userRepository.existsByEmail(any())).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("encoded");

        var response = authService.register(request);
        assertNotNull(response);
        org.junit.jupiter.api.Assertions.assertNull(response.getToken());
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, response.getRequiresEmailVerification());
    }

    @Test
    void loginShouldReturnAuthResponse() {
        LoginRequest request = new LoginRequest();
        request.setEmail("student@example.com");
        request.setPassword("password123");

        User user = User.builder().email("student@example.com").password("encoded").role(User.Role.STUDENT)
                .enabled(true).emailVerified(true).onboardingCompleted(null).build();
        when(loginAttemptService.isLocked(any())).thenReturn(false);
        when(authenticationManager.authenticate(any())).thenReturn(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        "student@example.com", "password123"));
        when(userRepository.findByEmail(any())).thenReturn(java.util.Optional.of(user));
        when(jwtUtil.generateToken(any())).thenReturn("jwt-token");

        var response = authService.login(request);
        assertNotNull(response.getToken());
    }
}
