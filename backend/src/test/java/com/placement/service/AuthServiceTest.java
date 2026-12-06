package com.placement.service;

import com.placement.config.JwtUtil;
import com.placement.dto.AuthResponse;
import com.placement.dto.LoginRequest;
import com.placement.dto.RegisterRequest;
import com.placement.entity.EmailVerificationToken;
import com.placement.entity.MobileOtpToken;
import com.placement.entity.PasswordResetToken;
import com.placement.entity.User;
import com.placement.event.UserEmailVerifiedEvent;
import com.placement.event.UserRegisteredEvent;
import com.placement.event.VerificationEmailRequestedEvent;
import com.placement.exception.EmailNotVerifiedException;
import com.placement.exception.RateLimitExceededException;
import com.placement.exception.ServiceUnavailableException;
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
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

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

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository,
                passwordEncoder,
                authenticationManager,
                jwtUtil,
                loginAttemptService,
                passwordResetTokenRepository,
                emailService,
                mobileOtpTokenRepository,
                smsService,
                eventPublisher,
                emailVerificationTokenRepository
        );
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new RuntimeException(ex);
        }
    }

    @Test
    void register_whenEmailDoesNotExist_encodesPassword_savesUser_generatesToken() {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("John Doe");
        request.setEmail("user@example.com");
        request.setPassword("rawPassword");
        request.setRole(User.Role.STUDENT.name());

        when(loginAttemptService.isRegistrationAllowed(any())).thenReturn(true);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);
        when(passwordEncoder.encode("rawPassword")).thenReturn("encodedPassword");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AuthResponse response = authService.register(request);

        assertNotNull(response);
        assertNull(response.getToken());
        assertEquals(User.Role.STUDENT.name(), response.getRole());
        assertEquals(Boolean.TRUE, response.getRequiresEmailVerification());
        assertTrue(response.getMessage().contains("verify your email"));

        verify(passwordEncoder).encode("rawPassword");
        verify(jwtUtil, never()).generateToken(any());
        verify(emailVerificationTokenRepository).save(any(EmailVerificationToken.class));
    }

    @Test
    void login_whenCredentialsValid_returnsTokenAndResetsAttempts() {
        LoginRequest request = new LoginRequest();
        request.setEmail("user@example.com");
        request.setPassword("correctPassword");

        Authentication auth = mock(Authentication.class);
        when(loginAttemptService.isLocked("user@example.com")).thenReturn(false);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);

        User user = User.builder()
                .email("user@example.com")
                .password("encodedPassword")
                .role(User.Role.STUDENT)
                .enabled(true)
                .build();
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(jwtUtil.generateToken(any(UserDetails.class))).thenReturn("jwt-token");

        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("jwt-token", response.getToken());
        assertEquals(User.Role.STUDENT.name(), response.getRole());
        verify(loginAttemptService).onSuccessfulLogin("user@example.com");
    }

    @Test
    void processOAuthPostLogin_whenUserDoesNotExist_createsStudentUserAndReturnsToken() {
        when(userRepository.findByEmail("newgoogle@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encodedRandomPass");
        when(jwtUtil.generateToken(any())).thenReturn("jwt-google-student");

        AuthResponse response = authService.processOAuthPostLogin("newgoogle@example.com", "Google Student", "sub123", "GOOGLE");

        assertNotNull(response);
        assertEquals("STUDENT", response.getRole());
        assertEquals("jwt-google-student", response.getToken());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User saved = userCaptor.getValue();
        assertEquals("newgoogle@example.com", saved.getEmail());
        assertEquals("Google Student", saved.getFullName());
        assertEquals(User.Role.STUDENT, saved.getRole());
        assertTrue(saved.isEnabled());
    }

    @Test
    void processOAuthPostLogin_whenUserExistsAsRecruiter_preservesRecruiterRole() {
        User existing = User.builder()
                .id(10L)
                .email("recruiter@example.com")
                .fullName("Existing Recruiter")
                .role(User.Role.RECRUITER)
                .enabled(true)
                .build();
        when(userRepository.findByEmail("recruiter@example.com")).thenReturn(Optional.of(existing));
        when(jwtUtil.generateToken(any())).thenReturn("jwt-google-recruiter");

        AuthResponse response = authService.processOAuthPostLogin("recruiter@example.com", "Google Recruiter", "sub456", "GOOGLE");

        assertNotNull(response);
        assertEquals("RECRUITER", response.getRole());
        assertEquals("jwt-google-recruiter", response.getToken());
    }

    @Test
    void processOAuthPostLogin_whenUserExistsAsAdmin_preservesAdminRole() {
        User existing = User.builder()
                .id(1L)
                .email("admin@example.com")
                .fullName("Existing Admin")
                .role(User.Role.ADMIN)
                .enabled(true)
                .build();
        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(existing));
        when(jwtUtil.generateToken(any())).thenReturn("jwt-google-admin");

        AuthResponse response = authService.processOAuthPostLogin("admin@example.com", "Admin Name", "sub789", "GOOGLE");

        assertNotNull(response);
        assertEquals("ADMIN", response.getRole());
        assertEquals("jwt-google-admin", response.getToken());
    }

    @Test
    void processOAuthPostLogin_whenUserIsDisabled_throwsDisabledException() {
        User disabled = User.builder()
                .id(11L)
                .email("disabled@example.com")
                .role(User.Role.STUDENT)
                .enabled(false)
                .build();
        when(userRepository.findByEmail("disabled@example.com")).thenReturn(Optional.of(disabled));

        assertThrows(DisabledException.class,
                () -> authService.processOAuthPostLogin("disabled@example.com", "Disabled User", "sub999", "GOOGLE"));
    }

    // ==========================================
    // MOBILE OTP TESTS
    // ==========================================

    @Test
    void requestMobileOtp_success() {
        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(Collections.emptyList());
        when(mobileOtpTokenRepository.countByPhoneNumberAndCreatedAtAfter(eq("+919876543210"), any())).thenReturn(0L);
        when(smsService.sendOtp(eq("+919876543210"), anyString())).thenReturn(true);

        String message = authService.requestMobileOtp("+919876543210");

        assertEquals("OTP has been sent to your mobile number.", message);
        verify(mobileOtpTokenRepository).save(any(MobileOtpToken.class));
        verify(smsService).sendOtp(eq("+919876543210"), contains("Campus Job"));
    }

    @Test
    void requestMobileOtp_whenCooldownActive_throwsRateLimitExceededException() {
        MobileOtpToken recentToken = MobileOtpToken.builder()
                .phoneNumber("+919876543210")
                .createdAt(LocalDateTime.now().minusSeconds(10)) // 10 seconds ago, within 60s cooldown
                .used(false)
                .build();

        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(List.of(recentToken));

        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> authService.requestMobileOtp("+919876543210"));

        assertTrue(ex.getMessage().contains("Please wait"));
        assertTrue(ex.getRetryAfterSeconds() > 0);
        verify(smsService, never()).sendOtp(anyString(), anyString());
    }

    @Test
    void requestMobileOtp_whenRateLimitExceeded_throwsRateLimitExceededException() {
        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(Collections.emptyList());
        when(mobileOtpTokenRepository.countByPhoneNumberAndCreatedAtAfter(eq("+919876543210"), any())).thenReturn(5L);

        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> authService.requestMobileOtp("+919876543210"));

        assertTrue(ex.getMessage().contains("Too many OTP requests"));
        verify(smsService, never()).sendOtp(anyString(), anyString());
    }

    @Test
    void requestMobileOtp_whenMaxResendsReached_throwsRateLimitExceededException() {
        MobileOtpToken exhaustedResends = MobileOtpToken.builder()
                .phoneNumber("+919876543210")
                .createdAt(LocalDateTime.now().minusSeconds(90))
                .expiry(LocalDateTime.now().plusMinutes(3))
                .resendCount(3)
                .used(false)
                .build();

        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(List.of(exhaustedResends));
        when(mobileOtpTokenRepository.countByPhoneNumberAndCreatedAtAfter(eq("+919876543210"), any())).thenReturn(4L);

        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> authService.requestMobileOtp("+919876543210"));

        assertTrue(ex.getMessage().contains("Maximum OTP resend limit reached"));
        verify(smsService, never()).sendOtp(anyString(), anyString());
    }

    @Test
    void requestMobileOtp_whenSmsDeliveryFails_throwsServiceUnavailableException() {
        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(Collections.emptyList());
        when(mobileOtpTokenRepository.countByPhoneNumberAndCreatedAtAfter(eq("+919876543210"), any())).thenReturn(0L);
        when(smsService.sendOtp(anyString(), anyString())).thenReturn(false);

        assertThrows(ServiceUnavailableException.class,
                () -> authService.requestMobileOtp("+919876543210"));
    }

    @Test
    void requestMobileOtp_whenInvalidPhone_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> authService.requestMobileOtp("123"));
        assertThrows(IllegalArgumentException.class, () -> authService.requestMobileOtp("invalid-phone-abc"));
    }

    @Test
    void verifyMobileOtp_whenNewUser_createsStudentAccountAndReturnsToken() {
        String rawOtp = "123456";
        MobileOtpToken token = MobileOtpToken.builder()
                .id(10L)
                .phoneNumber("+919876543210")
                .otpHash(sha256(rawOtp))
                .expiry(LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .used(false)
                .build();

        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(List.of(token));
        when(mobileOtpTokenRepository.consumeValidOtp(eq(10L), eq(3), any())).thenReturn(1);
        when(userRepository.findByPhoneNumber("+919876543210")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encodedPassword");
        when(jwtUtil.generateToken(any(UserDetails.class))).thenReturn("jwt-mobile-student");

        AuthResponse response = authService.verifyMobileOtp("+919876543210", rawOtp);

        assertNotNull(response);
        assertEquals("STUDENT", response.getRole());
        assertEquals("jwt-mobile-student", response.getToken());
        verify(mobileOtpTokenRepository).consumeValidOtp(eq(10L), eq(3), any());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User savedUser = userCaptor.getValue();
        assertEquals("+919876543210", savedUser.getPhoneNumber());
        assertTrue(savedUser.isPhoneVerified());
        assertTrue(savedUser.isEnabled());
        assertEquals(User.Role.STUDENT, savedUser.getRole());
    }

    @Test
    void verifyMobileOtp_whenExistingRecruiter_preservesRecruiterRole() {
        String rawOtp = "654321";
        MobileOtpToken token = MobileOtpToken.builder()
                .id(11L)
                .phoneNumber("+919876543210")
                .otpHash(sha256(rawOtp))
                .expiry(LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .used(false)
                .build();

        User existingRecruiter = User.builder()
                .id(20L)
                .email("recruiter@example.com")
                .phoneNumber("+919876543210")
                .role(User.Role.RECRUITER)
                .enabled(true)
                .build();

        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(List.of(token));
        when(mobileOtpTokenRepository.consumeValidOtp(eq(11L), eq(3), any())).thenReturn(1);
        when(userRepository.findByPhoneNumber("+919876543210")).thenReturn(Optional.of(existingRecruiter));
        when(jwtUtil.generateToken(any(UserDetails.class))).thenReturn("jwt-mobile-recruiter");

        AuthResponse response = authService.verifyMobileOtp("+919876543210", rawOtp);

        assertNotNull(response);
        assertEquals("RECRUITER", response.getRole());
        assertEquals("jwt-mobile-recruiter", response.getToken());
        assertTrue(existingRecruiter.isPhoneVerified());
    }

    @Test
    void verifyMobileOtp_whenExistingAdmin_preservesAdminRole() {
        String rawOtp = "112233";
        MobileOtpToken token = MobileOtpToken.builder()
                .id(12L)
                .phoneNumber("+919876543210")
                .otpHash(sha256(rawOtp))
                .expiry(LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .used(false)
                .build();

        User existingAdmin = User.builder()
                .id(1L)
                .email("admin@example.com")
                .phoneNumber("+919876543210")
                .role(User.Role.ADMIN)
                .enabled(true)
                .build();

        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(List.of(token));
        when(mobileOtpTokenRepository.consumeValidOtp(eq(12L), eq(3), any())).thenReturn(1);
        when(userRepository.findByPhoneNumber("+919876543210")).thenReturn(Optional.of(existingAdmin));
        when(jwtUtil.generateToken(any(UserDetails.class))).thenReturn("jwt-mobile-admin");

        AuthResponse response = authService.verifyMobileOtp("+919876543210", rawOtp);

        assertNotNull(response);
        assertEquals("ADMIN", response.getRole());
        assertEquals("jwt-mobile-admin", response.getToken());
    }

    @Test
    void verifyMobileOtp_whenUserDisabled_throwsDisabledException() {
        String rawOtp = "123456";
        MobileOtpToken token = MobileOtpToken.builder()
                .id(13L)
                .phoneNumber("+919876543210")
                .otpHash(sha256(rawOtp))
                .expiry(LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .used(false)
                .build();

        User disabledUser = User.builder()
                .id(5L)
                .email("disabled@example.com")
                .phoneNumber("+919876543210")
                .role(User.Role.STUDENT)
                .enabled(false)
                .build();

        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(List.of(token));
        when(mobileOtpTokenRepository.consumeValidOtp(eq(13L), eq(3), any())).thenReturn(1);
        when(userRepository.findByPhoneNumber("+919876543210")).thenReturn(Optional.of(disabledUser));

        assertThrows(DisabledException.class,
                () -> authService.verifyMobileOtp("+919876543210", rawOtp));
    }

    @Test
    void verifyMobileOtp_whenInvalidOtp_incrementsAttempts() {
        MobileOtpToken token = MobileOtpToken.builder()
                .id(14L)
                .phoneNumber("+919876543210")
                .otpHash(sha256("123456"))
                .expiry(LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .used(false)
                .build();

        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(List.of(token));

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> authService.verifyMobileOtp("+919876543210", "999999"));

        assertTrue(ex.getMessage().contains("2 attempt(s) remaining"));
        verify(mobileOtpTokenRepository).incrementFailedAttempts(14L, 3);
    }

    @Test
    void verifyMobileOtp_whenExpired_throwsBadCredentialsException() {
        MobileOtpToken token = MobileOtpToken.builder()
                .id(15L)
                .phoneNumber("+919876543210")
                .otpHash(sha256("123456"))
                .expiry(LocalDateTime.now().minusMinutes(1)) // Expired 1 min ago
                .attempts(0)
                .used(false)
                .build();

        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(List.of(token));

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> authService.verifyMobileOtp("+919876543210", "123456"));

        assertTrue(ex.getMessage().contains("expired"));
        verify(mobileOtpTokenRepository).invalidateActiveTokensForPhone("+919876543210");
    }

    @Test
    void verifyMobileOtp_whenNoActiveToken_throwsBadCredentialsException() {
        when(mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate("+919876543210"))
                .thenReturn(Collections.emptyList());

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> authService.verifyMobileOtp("+919876543210", "123456"));

        assertTrue(ex.getMessage().contains("No active OTP request"));
    }

    @Test
    void resetPassword_incrementsTokenVersion_andMarksTokenUsed() {
        String rawToken = "valid-reset-token-123";
        String tokenHash = sha256(rawToken);
        User user = User.builder()
                .id(42L)
                .email("reset@example.com")
                .password("oldEncoded")
                .role(User.Role.STUDENT)
                .enabled(true)
                .tokenVersion(2)
                .build();
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .tokenHash(tokenHash)
                .user(user)
                .expiry(LocalDateTime.now().plusMinutes(15))
                .used(false)
                .build();

        when(passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash)).thenReturn(Optional.of(resetToken));
        when(passwordResetTokenRepository.consumeValidToken(eq(tokenHash), any())).thenReturn(1);
        when(passwordEncoder.encode("NewStrongPass@123")).thenReturn("newEncoded");

        String msg = authService.resetPassword(rawToken, "NewStrongPass@123");

        assertTrue(msg.contains("Password reset successful"));
        assertEquals(3, user.getTokenVersion());
        assertEquals("newEncoded", user.getPassword());
        verify(userRepository).save(user);
        verify(passwordResetTokenRepository).consumeValidToken(eq(tokenHash), any());
        verify(passwordResetTokenRepository).invalidateAllUnusedForUser(42L);
        verify(loginAttemptService).onSuccessfulLogin("reset@example.com");
    }

    @Test
    void resetPassword_whenUserDisabled_throwsDisabledException_withoutConsuming() {
        String rawToken = "disabled-user-token";
        String tokenHash = sha256(rawToken);
        User disabledUser = User.builder()
                .id(99L)
                .email("disabled@example.com")
                .password("oldEncoded")
                .role(User.Role.STUDENT)
                .enabled(false)
                .tokenVersion(0)
                .build();
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .tokenHash(tokenHash)
                .user(disabledUser)
                .expiry(LocalDateTime.now().plusMinutes(15))
                .used(false)
                .build();

        when(passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash)).thenReturn(Optional.of(resetToken));

        assertThrows(DisabledException.class,
                () -> authService.resetPassword(rawToken, "NewStrongPass@123"));
        verify(passwordResetTokenRepository, never()).consumeValidToken(anyString(), any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPassword_whenConcurrentRaceLost_throwsIllegalArgumentException() {
        String rawToken = "raced-reset-token";
        String tokenHash = sha256(rawToken);
        User user = User.builder()
                .id(55L)
                .email("race@example.com")
                .enabled(true)
                .build();
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .tokenHash(tokenHash)
                .user(user)
                .expiry(LocalDateTime.now().plusMinutes(15))
                .used(false)
                .build();

        when(passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash)).thenReturn(Optional.of(resetToken));
        when(passwordResetTokenRepository.consumeValidToken(eq(tokenHash), any())).thenReturn(0);

        assertThrows(IllegalArgumentException.class,
                () -> authService.resetPassword(rawToken, "NewStrongPass@123"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPassword_whenPasswordTooLongForBcrypt_throwsIllegalArgumentException() {
        String over72Bytes = "a".repeat(73);
        assertThrows(IllegalArgumentException.class,
                () -> authService.resetPassword("some-token", over72Bytes));
    }

    @Test
    void requestPasswordReset_whenUserDisabled_doesNotCreateTokenOrSendEmail() {
        User disabledUser = User.builder()
                .id(7L)
                .email("disabled@example.com")
                .enabled(false)
                .build();

        when(emailService.isProductionWithoutEmail()).thenReturn(false);
        when(userRepository.findByEmail("disabled@example.com")).thenReturn(Optional.of(disabledUser));

        String response = authService.requestPasswordReset("disabled@example.com");

        assertTrue(response.contains("If that email address is registered"));
        verify(passwordResetTokenRepository, never()).save(any());
        verify(emailService, never()).sendPasswordResetEmail(anyString(), anyString(), anyInt());
    }

    @Test
    void register_publishesVerificationEventOnceForStudentAndRecruiter_andNeverOnLoginOrDuplicate() {
        RegisterRequest studentReq = new RegisterRequest();
        studentReq.setFullName("Aarav Student");
        studentReq.setEmail("AARAV@Example.com");
        studentReq.setPassword("StrongPass@123");
        studentReq.setRole("STUDENT");

        when(loginAttemptService.isRegistrationAllowed(any())).thenReturn(true);
        when(userRepository.existsByEmail("aarav@example.com")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("aarav@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });

        authService.register(studentReq);

        ArgumentCaptor<VerificationEmailRequestedEvent> eventCaptor =
                ArgumentCaptor.forClass(VerificationEmailRequestedEvent.class);
        verify(eventPublisher, times(1)).publishEvent(eventCaptor.capture());
        assertEquals(42L, eventCaptor.getValue().userId());
        assertEquals("aarav@example.com", eventCaptor.getValue().email());
        assertEquals("Aarav Student", eventCaptor.getValue().fullName());
        assertEquals(User.Role.STUDENT, eventCaptor.getValue().role());
        assertNotNull(eventCaptor.getValue().rawToken());
        assertFalse(eventCaptor.getValue().rawToken().isBlank());
        assertFalse(eventCaptor.getValue().toString().contains(eventCaptor.getValue().rawToken()));

        clearInvocations(eventPublisher);

        RegisterRequest recruiterReq = new RegisterRequest();
        recruiterReq.setFullName("Priya Recruiter");
        recruiterReq.setEmail("priya@company.com");
        recruiterReq.setPassword("StrongPass@123");
        recruiterReq.setRole("RECRUITER");
        when(userRepository.existsByEmail("priya@company.com")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("priya@company.com")).thenReturn(false);

        authService.register(recruiterReq);
        verify(eventPublisher, times(1)).publishEvent(eventCaptor.capture());
        assertEquals(User.Role.RECRUITER, eventCaptor.getValue().role());
        assertEquals("priya@company.com", eventCaptor.getValue().email());

        clearInvocations(eventPublisher);

        when(userRepository.existsByEmail("dup@example.com")).thenReturn(true);
        RegisterRequest dupReq = new RegisterRequest();
        dupReq.setEmail("dup@example.com");
        dupReq.setPassword("StrongPass@123");
        dupReq.setRole("STUDENT");
        assertThrows(IllegalArgumentException.class, () -> authService.register(dupReq));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void login_whenEmailPendingVerification_throwsEmailNotVerifiedExceptionWithoutJwt() {
        LoginRequest request = new LoginRequest();
        request.setEmail("unverified@example.com");
        request.setPassword("StrongPass@123");

        User unverified = User.builder()
                .id(88L)
                .email("unverified@example.com")
                .password("encoded")
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(false)
                .build();

        when(loginAttemptService.isLocked("unverified@example.com")).thenReturn(false);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(mock(Authentication.class));
        when(userRepository.findByEmail("unverified@example.com")).thenReturn(Optional.of(unverified));

        assertThrows(EmailNotVerifiedException.class, () -> authService.login(request));
        verify(jwtUtil, never()).generateToken(any());
    }
}
