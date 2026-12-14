package com.placement.service;

import com.placement.config.JwtUtil;
import com.placement.config.AppUserDetails;
import com.placement.dto.AuthResponse;
import com.placement.dto.LoginRequest;
import com.placement.dto.RegisterRequest;
import com.placement.entity.EmailVerificationToken;
import com.placement.entity.MobileOtpToken;
import com.placement.entity.PasswordResetToken;
import com.placement.entity.User;
import com.placement.event.UserEmailVerifiedEvent;
import com.placement.event.VerificationEmailRequestedEvent;
import com.placement.exception.EmailNotVerifiedException;
import com.placement.exception.InvalidOtpException;
import com.placement.exception.PhoneAlreadyRegisteredException;
import com.placement.exception.RateLimitExceededException;
import com.placement.exception.ServiceUnavailableException;
import com.placement.repository.EmailVerificationTokenRepository;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import com.placement.repository.UserRepository;
import com.placement.validation.PhoneNumberNormalizer;
import com.placement.validation.PasswordPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final LoginAttemptService loginAttemptService;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailService emailService;
    private final MobileOtpTokenRepository mobileOtpTokenRepository;
    private final SmsService smsService;
    private final ApplicationEventPublisher eventPublisher;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final OtpDispatchCoordinator otpDispatchCoordinator;

    @Value("${app.otp.hash-secret:}")
    private String otpHashSecret;

    @Value("${app.otp.allowed-country-codes:+91}")
    private String allowedCountryCodes;

    @Value("${app.otp.daily-sms-limit:100}")
    private int dailySmsLimit;

    @Value("${app.otp.max-requests-per-hour:5}")
    private int maxOtpRequestsPerHour = 5;

    @Value("${app.otp.max-resends:3}")
    private int maxOtpResends = 3;

    @Value("${app.otp.cooldown-seconds:60}")
    private int otpCooldownSeconds = 60;

    @Value("${app.otp.max-attempts:3}")
    private int maxOtpAttempts = 3;

    @Value("${app.otp.ttl-minutes:5}")
    private int otpTtlMinutes = 5;

    @Value("${app.password-reset.token-ttl-minutes:15}")
    private int passwordResetTokenTtlMinutes = 15;

    @Value("${app.frontend.url:http://localhost:3000}")
    private String frontendUrl;

    private Clock clock = Clock.systemUTC();
    private final ConcurrentHashMap<LocalDate, AtomicInteger> dailySmsReservations = new ConcurrentHashMap<>();

    @Autowired
    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtUtil jwtUtil,
            LoginAttemptService loginAttemptService,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailService emailService,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            SmsService smsService,
            ApplicationEventPublisher eventPublisher,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            OtpDispatchCoordinator otpDispatchCoordinator) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.loginAttemptService = loginAttemptService;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailService = emailService;
        this.mobileOtpTokenRepository = mobileOtpTokenRepository;
        this.smsService = smsService;
        this.eventPublisher = eventPublisher;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.otpDispatchCoordinator = otpDispatchCoordinator;
    }

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtUtil jwtUtil,
            LoginAttemptService loginAttemptService,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailService emailService,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            SmsService smsService,
            ApplicationEventPublisher eventPublisher,
            EmailVerificationTokenRepository emailVerificationTokenRepository) {
        this(userRepository, passwordEncoder, authenticationManager, jwtUtil, loginAttemptService,
                passwordResetTokenRepository, emailService, mobileOtpTokenRepository, smsService,
                eventPublisher, emailVerificationTokenRepository, null);
    }

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtUtil jwtUtil,
            LoginAttemptService loginAttemptService,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailService emailService,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            SmsService smsService,
            ApplicationEventPublisher eventPublisher,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            String otpHashSecret,
            Clock clock) {
        this(userRepository, passwordEncoder, authenticationManager, jwtUtil, loginAttemptService,
                passwordResetTokenRepository, emailService, mobileOtpTokenRepository, smsService,
                eventPublisher, emailVerificationTokenRepository);
        this.otpHashSecret = otpHashSecret;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public record DailySmsReservation(LocalDate date) {}

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (email.endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN)) {
            throw new IllegalArgumentException("Demo email addresses cannot be registered.");
        }
        if (!loginAttemptService.isRegistrationAllowed(email)) {
            throw new RateLimitExceededException("Too many registration attempts.", loginAttemptService.getRegistrationRetryAfterSeconds(email));
        }
        PasswordPolicy.validateNewPassword(request.getPassword());
        if (userRepository.existsByEmail(email) || userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email already exists");
        }

        User.Role role;
        try {
            role = "RECRUITER".equalsIgnoreCase(request.getRole()) ? User.Role.RECRUITER : User.Role.valueOf(request.getRole().toUpperCase(Locale.ROOT));
        } catch (RuntimeException ex) {
            role = User.Role.STUDENT;
        }
        if (role == User.Role.ADMIN) role = User.Role.STUDENT;

        String pendingPhone = null;
        if (request.getPhoneNumber() != null && !request.getPhoneNumber().isBlank()) {
            pendingPhone = normalizePhone(request.getPhoneNumber());
            boolean alreadyVerified = userRepository.findByPhoneNumber(pendingPhone)
                    .map(User::isPhoneVerified).orElse(false);
            if (alreadyVerified) {
                throw new PhoneAlreadyRegisteredException(
                        "This mobile number is already registered with another account.");
            }
        }

        User user = User.builder()
                .email(email)
                .fullName(request.getFullName())
                .phoneNumber(null)
                .pendingPhoneNumber(pendingPhone)
                .phoneVerified(false)
                .onboardingCompleted(Boolean.TRUE)
                .emailVerified(Boolean.FALSE)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(role)
                .enabled(false)
                .build();
        userRepository.save(user);

        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
        emailVerificationTokenRepository.invalidateAllUnusedForUser(user.getId());
        EmailVerificationToken verification = EmailVerificationToken.builder()
                .tokenHash(sha256(rawToken))
                .user(user)
                .expiry(LocalDateTime.now(clock).plusHours(24))
                .used(false)
                .build();
        emailVerificationTokenRepository.save(verification);

        eventPublisher.publishEvent(new VerificationEmailRequestedEvent(
                user.getId(), user.getEmail(), user.getFullName(), user.getRole(), rawToken, 24));

        return AuthResponse.builder()
                .role(role.name())
                .message("Please verify your email address before logging in.")
                .requiresEmailVerification(Boolean.TRUE)
                .phoneVerified(Boolean.FALSE)
                .pendingPhoneNumber(pendingPhone)
                .requiresPhoneOnboarding(Boolean.FALSE)
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (PasswordPolicy.utf8ByteLength(request.getPassword()) > PasswordPolicy.MAX_BCRYPT_BYTES) {
            throw new IllegalArgumentException("Password must not exceed 72 bytes");
        }
        if (loginAttemptService.isLocked(email)) {
            throw new RateLimitExceededException("Too many failed login attempts.", loginAttemptService.getLockoutRemainingSeconds(email));
        }
        User account = userRepository.findByEmail(email).orElse(null);
        if (account != null && Boolean.FALSE.equals(account.getEmailVerified())) {
            if (!passwordEncoder.matches(request.getPassword(), account.getPassword())) {
                loginAttemptService.onFailedAttempt(email);
                throw new BadCredentialsException("Bad credentials");
            }
            throw new EmailNotVerifiedException("Please verify your email address before logging in.");
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword()));
            User user = userRepository.findByEmail(email).orElseThrow();
            if (user.getEmailVerified() != null && !Boolean.TRUE.equals(user.getEmailVerified())) {
                throw new EmailNotVerifiedException("Please verify your email address before logging in.");
            }
            if (!user.isEnabled()) throw new DisabledException("Account is disabled");
            loginAttemptService.onSuccessfulLogin(email);
            AuthResponse.AuthResponseBuilder response = AuthResponse.builder()
                    .role(user.getRole().name())
                    .message("Login successful")
                    .requiresPhoneOnboarding(user.isPhoneOnboardingRequired())
                    .phoneVerified(user.isPhoneVerified())
                    .pendingPhoneNumber(user.getPendingPhoneNumber());
            if (user.isPhoneOnboardingRequired()) {
                response.onboardingToken(jwtUtil.generateOnboardingToken(user.getEmail(), user.getId()));
            } else {
                response.token(jwtUtil.generateToken(AppUserDetails.from(user)));
            }
            return response.build();
        } catch (BadCredentialsException ex) {
            loginAttemptService.onFailedAttempt(email);
            throw ex;
        }
    }

    @Transactional
    public AuthResponse verifyEmail(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) throw new IllegalArgumentException("Verification token is required");
        String hash = sha256(rawToken.trim());
        EmailVerificationToken token = emailVerificationTokenRepository.findByTokenHashForUpdate(hash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired verification token"));
        if (token.isUsed()) throw new IllegalArgumentException("Verification token has already been used");
        LocalDateTime now = LocalDateTime.now(clock);
        if (token.getExpiry() == null || !token.getExpiry().isAfter(now)) {
            throw new IllegalArgumentException("Verification token has expired");
        }
        if (emailVerificationTokenRepository.consumeValidToken(hash, now) != 1) {
            throw new IllegalArgumentException("Verification token has already been used");
        }
        User user = token.getUser();
        user.setEmailVerified(Boolean.TRUE);
        user.setEnabled(true);
        if (user.getRole() == User.Role.STUDENT || user.getRole() == User.Role.RECRUITER) {
            user.setOnboardingCompleted(false);
        }
        userRepository.save(user);
        eventPublisher.publishEvent(new UserEmailVerifiedEvent(user.getId(), user.getEmail(), user.getFullName(), user.getRole()));

        AuthResponse.AuthResponseBuilder response = AuthResponse.builder()
                .role(user.getRole().name())
                .message("Email verified successfully.")
                .verified(Boolean.TRUE)
                .requiresPhoneOnboarding(user.isPhoneOnboardingRequired())
                .phoneVerified(user.isPhoneVerified());
        if (user.isPhoneOnboardingRequired()) {
            response.onboardingToken(jwtUtil.generateOnboardingToken(user.getEmail(), user.getId()));
        }
        return response.build();
    }

    @Transactional
    public String resendVerificationEmail(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        userRepository.findByEmail(normalized).ifPresent(user -> {
            if (!Boolean.TRUE.equals(user.getEmailVerified())) {
                String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
                emailVerificationTokenRepository.invalidateAllUnusedForUser(user.getId());
                emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                        .tokenHash(sha256(rawToken)).user(user)
                        .expiry(LocalDateTime.now(clock).plusHours(24)).used(false).build());
                eventPublisher.publishEvent(new VerificationEmailRequestedEvent(
                        user.getId(), user.getEmail(), user.getFullName(), user.getRole(), rawToken, 24));
            }
        });
        return "If that email address is registered, a verification link has been sent.";
    }

    @Transactional
    public AuthResponse processOAuthPostLogin(String email, String fullName, String providerId, String provider) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalized).orElse(null);
        boolean isNewUser = user == null;
        boolean emailWasUnverified = isNewUser || !Boolean.TRUE.equals(user.getEmailVerified());
        if (isNewUser) {
            User newUser = User.builder()
                    .email(normalized).fullName(fullName).password(passwordEncoder.encode(UUID.randomUUID().toString()))
                    .role(User.Role.STUDENT).enabled(true).emailVerified(Boolean.TRUE)
                    .onboardingCompleted(false).phoneVerified(false).build();
            if ("FIREBASE".equalsIgnoreCase(provider)) newUser.setFirebaseUid(providerId);
            else newUser.setGoogleId(providerId);
            User saved = userRepository.save(newUser);
            user = saved == null ? newUser : saved;
        } else if (emailWasUnverified) {
            boolean hasPendingVerification = emailVerificationTokenRepository
                    .existsByUser_IdAndUsedFalseAndExpiryAfter(user.getId(), LocalDateTime.now(clock));
            if (!user.isEnabled() && !hasPendingVerification) {
                throw new DisabledException("Account is disabled");
            }
            user.setEmailVerified(Boolean.TRUE);
            user.setEnabled(true);
            user.setOnboardingCompleted(false);
            userRepository.save(user);
            emailVerificationTokenRepository.invalidateAllUnusedForUser(user.getId());
        }
        if (!user.isEnabled()) throw new DisabledException("Account is disabled");
        boolean providerIdAdded = false;
        if ("FIREBASE".equalsIgnoreCase(provider) && user.getFirebaseUid() == null) {
            user.setFirebaseUid(providerId);
            providerIdAdded = true;
        }
        if (!"FIREBASE".equalsIgnoreCase(provider) && user.getGoogleId() == null) {
            user.setGoogleId(providerId);
            providerIdAdded = true;
        }
        if (!isNewUser && providerIdAdded) userRepository.save(user);
        if (emailWasUnverified) {
            eventPublisher.publishEvent(new UserEmailVerifiedEvent(
                    user.getId(), user.getEmail(), user.getFullName(), user.getRole()));
        }
        AuthResponse.AuthResponseBuilder response = AuthResponse.builder()
                .role(user.getRole().name())
                .message("Google authentication successful")
                .requiresPhoneOnboarding(user.isPhoneOnboardingRequired())
                .phoneVerified(user.isPhoneVerified())
                .pendingPhoneNumber(user.getPendingPhoneNumber());
        if (user.isPhoneOnboardingRequired()) {
            response.onboardingToken(jwtUtil.generateOnboardingToken(user.getEmail(), user.getId()));
        } else {
            response.token(jwtUtil.generateToken(AppUserDetails.from(user)));
        }
        return response.build();
    }

    @Transactional
    public String requestPasswordReset(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        String genericMessage = "If that email address is registered, a password reset link has been sent.";
        if (normalized.isBlank()
                || normalized.endsWith("@phone.campusjob.local")
                || normalized.endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN)
                || emailService.isProductionWithoutEmail()) {
            return genericMessage;
        }

        userRepository.findByEmail(normalized)
                .or(() -> userRepository.findByEmailIgnoreCase(normalized))
                .filter(User::isEnabled)
                .filter(user -> !user.isDemoData())
                .ifPresent(user -> {
                    passwordResetTokenRepository.invalidateAllUnusedForUser(user.getId());
                    String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
                    PasswordResetToken token = PasswordResetToken.builder()
                            .tokenHash(sha256(rawToken))
                            .user(user)
                            .expiry(LocalDateTime.now(clock).plusMinutes(passwordResetTokenTtlMinutes))
                            .used(false)
                            .build();
                    passwordResetTokenRepository.save(token);
                    String baseUrl = frontendUrl == null || frontendUrl.isBlank()
                            ? "http://localhost:3000" : frontendUrl.replaceAll("/+$", "");
                    emailService.sendPasswordResetEmail(user.getEmail(),
                            baseUrl + "/reset-password?token=" + rawToken, passwordResetTokenTtlMinutes);
                });
        return genericMessage;
    }

    @Transactional
    public String resetPassword(String rawToken, String newPassword) {
        if (rawToken == null || rawToken.isBlank()) throw new IllegalArgumentException("Token is required");
        PasswordPolicy.validateNewPassword(newPassword);
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must not exceed 72 bytes");
        }

        String tokenHash = sha256(rawToken.trim());
        LocalDateTime now = LocalDateTime.now(clock);
        PasswordResetToken token = passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash)
                .filter(candidate -> !candidate.isUsed())
                .filter(candidate -> candidate.getExpiry() != null && candidate.getExpiry().isAfter(now))
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired reset token"));
        User user = token.getUser();
        if (user == null) throw new IllegalArgumentException("Invalid reset token");
        if (user.isDemoData()) throw new DisabledException("Demonstration accounts cannot reset passwords.");
        if (!user.isEnabled()) throw new DisabledException("Account is disabled");
        if (passwordResetTokenRepository.consumeValidToken(tokenHash, now) != 1) {
            throw new IllegalArgumentException("Invalid or expired reset token");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.incrementTokenVersion();
        userRepository.save(user);
        passwordResetTokenRepository.invalidateAllUnusedForUser(user.getId());
        loginAttemptService.onSuccessfulLogin(user.getEmail());
        return "Password reset successful. You can now log in with your new password.";
    }

    @Transactional
    public String requestMobileOtp(String phoneNumber) {
        String canonical = normalizePhone(phoneNumber);
        return dispatchOtp(canonical, MobileOtpToken.PURPOSE_LOGIN, null);
    }

    public Map<String, Object> getAccountPhoneStatus(String authenticatedEmail) {
        User user = resolveEnabledUserByEmail(authenticatedEmail);
        Map<String, Object> response = new java.util.LinkedHashMap<>();
        response.put("email", user.getEmail());
        response.put("role", user.getRole().name());
        response.put("phoneNumber", user.getPhoneNumber());
        response.put("pendingPhoneNumber", user.getPendingPhoneNumber());
        response.put("phoneVerified", user.isPhoneVerified());
        response.put("requiresPhoneOnboarding", user.isPhoneOnboardingRequired());
        response.put("smsAvailable", otpHashSecret != null && !otpHashSecret.isBlank()
                && dailySmsLimit > 0 && smsService.isDispatchAvailable());
        return response;
    }

    @Transactional
    public String requestAccountPhoneLinkOtp(String authenticatedEmail, String rawPhoneNumber) {
        User user = resolveEnabledUserByEmail(authenticatedEmail);
        String canonical = normalizePhone(rawPhoneNumber);
        ensurePhoneAvailable(canonical, user.getId());
        if (user.isPhoneVerified() && canonical.equals(user.getPhoneNumber())) {
            throw new IllegalArgumentException("This mobile number is already verified on your account.");
        }
        User managed = userRepository.findByIdForUpdate(user.getId()).orElse(user);
        managed.setPendingPhoneNumber(canonical);
        userRepository.save(managed);
        return dispatchOtp(canonical, MobileOtpToken.PURPOSE_LINK_PHONE, user.getId());
    }

    @Transactional(noRollbackFor = {IllegalArgumentException.class, BadCredentialsException.class})
    public AuthResponse verifyAccountPhoneLinkOtp(String authenticatedEmail, String rawPhoneNumber, String rawOtp) {
        User user = resolveEnabledUserByEmail(authenticatedEmail);
        String canonical = normalizePhone(rawPhoneNumber);
        validateAndConsumeOtpToken(canonical, rawOtp, MobileOtpToken.PURPOSE_LINK_PHONE, user.getId());
        User managed = userRepository.findByIdForUpdate(user.getId()).orElse(user);
        ensurePhoneAvailable(canonical, managed.getId());
        managed.setPhoneNumber(canonical);
        managed.setPendingPhoneNumber(null);
        managed.setPhoneVerified(true);
        managed.setOnboardingCompleted(true);
        userRepository.save(managed);
        return AuthResponse.builder().role(managed.getRole().name()).phoneVerified(true)
                .phoneNumber(canonical).requiresPhoneOnboarding(false)
                .message("Mobile number verified and linked to your account.").build();
    }

    private User resolveEnabledUserByEmail(String emailAddress) {
        String email = emailAddress == null ? "" : emailAddress.trim().toLowerCase(Locale.ROOT);
        if (email.isBlank()) throw new BadCredentialsException("Authentication required");
        User user = userRepository.findByEmail(email)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        if (user.isDemoData() || email.endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN)) {
            throw new DisabledException("Demonstration accounts cannot authenticate.");
        }
        if (!user.isEnabled()) throw new DisabledException("Account is disabled");
        return user;
    }

    private void validateAndConsumeOtpToken(String canonical, String rawOtp, String expectedPurpose, Long expectedUserId) {
        if (rawOtp == null || rawOtp.isBlank()) throw new InvalidOtpException("OTP is required");
        MobileOtpToken token = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(canonical).stream()
                .filter(candidate -> expectedPurpose.equals(candidate.getPurpose())
                        && expectedUserId.equals(candidate.getUserId()))
                .findFirst()
                .orElseThrow(() -> new InvalidOtpException("No active OTP request found for this action."));
        LocalDateTime now = LocalDateTime.now(clock);
        if (token.getExpiry() == null || !token.getExpiry().isAfter(now)) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(canonical);
            throw new InvalidOtpException("OTP has expired. Please request a new one.");
        }
        if (token.getAttempts() >= maxOtpAttempts) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(canonical);
            throw new InvalidOtpException("Too many invalid attempts. Please request a new OTP.");
        }
        String expectedHash = hmacSha256Otp(canonical, rawOtp.trim());
        if (!MessageDigest.isEqual(token.getOtpHash().getBytes(StandardCharsets.UTF_8),
                expectedHash.getBytes(StandardCharsets.UTF_8))) {
            mobileOtpTokenRepository.incrementFailedAttempts(token.getId(), maxOtpAttempts);
            throw new InvalidOtpException("Invalid OTP");
        }
        if (mobileOtpTokenRepository.consumeValidOtp(token.getId(), maxOtpAttempts, now) != 1) {
            throw new InvalidOtpException("OTP is no longer valid. Please request a new one.");
        }
        mobileOtpTokenRepository.invalidateOtherActiveTokensForPhone(canonical, token.getId());
    }

    private String dispatchOtp(String canonical, String purpose, Long userId) {
        if (otpHashSecret == null || otpHashSecret.isBlank() || dailySmsLimit <= 0) {
            throw new ServiceUnavailableException("Mobile OTP service is currently unavailable.");
        }
        if (otpDispatchCoordinator != null) {
            return otpDispatchCoordinator.issueAndDispatchOtp(
                    canonical,
                    purpose,
                    userId,
                    new OtpDispatchCoordinator.OtpPolicy(
                            otpTtlMinutes,
                            otpCooldownSeconds,
                            maxOtpRequestsPerHour,
                            maxOtpResends,
                            dailySmsLimit),
                    this::hmacSha256Otp);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<MobileOtpToken> active = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(canonical);
        MobileOtpToken current = active == null || active.isEmpty() ? null : active.get(0);
        MobileOtpToken latest = mobileOtpTokenRepository
                .findTopByPhoneNumberOrderByCreatedAtDescIdDesc(canonical).orElse(null);
        LocalDateTime latestCreatedAt = latestCreatedAt(current, latest);
        if (latestCreatedAt != null) {
            LocalDateTime cooldownEnds = latestCreatedAt.plusSeconds(otpCooldownSeconds);
            if (cooldownEnds.isAfter(now)) {
                long waitSeconds = Math.max(1L,
                        java.time.Duration.between(now, cooldownEnds).getSeconds() + 1);
                throw new RateLimitExceededException(
                        "Please wait " + waitSeconds + " seconds before requesting another OTP.", waitSeconds);
            }
        }
        if (mobileOtpTokenRepository.countByPhoneNumberAndCreatedAtAfter(canonical, now.minusHours(1))
                >= maxOtpRequestsPerHour) {
            throw new RateLimitExceededException(
                    "Too many OTP requests for this phone number. Please try again later.", 3600);
        }

        int nextResendCount = 0;
        if (current != null && !current.isUsed()
                && current.getExpiry() != null && current.getExpiry().isAfter(now)) {
            nextResendCount = current.getResendCount() + 1;
            if (nextResendCount > maxOtpResends) {
                long retryAfter = Math.max(60L,
                        java.time.Duration.between(now, current.getExpiry()).getSeconds() + 1);
                throw new RateLimitExceededException(
                        "Maximum OTP resend limit reached. Please try again later.", retryAfter);
            }
        }

        DailySmsReservation reservation = reserveDailySmsSlot();
        try {
            String otp = String.format("%06d", new SecureRandom().nextInt(1_000_000));
            boolean sent = smsService.sendOtp(canonical,
                    "Your Campus Job verification code is " + otp + ". Valid for " + otpTtlMinutes + " minutes.");
            if (!sent) {
                throw new ServiceUnavailableException("Mobile OTP service is currently unavailable.");
            }
            if (current != null) mobileOtpTokenRepository.invalidateActiveTokensForPhone(canonical);
            MobileOtpToken token = MobileOtpToken.builder()
                    .phoneNumber(canonical)
                    .otpHash(hmacSha256Otp(canonical, otp))
                    .expiry(now.plusMinutes(otpTtlMinutes))
                    .purpose(purpose)
                    .userId(userId)
                    .attempts(0)
                    .resendCount(nextResendCount)
                    .createdAt(now)
                    .used(false)
                    .build();
            mobileOtpTokenRepository.save(token);
            return "OTP has been sent to your mobile number.";
        } catch (RuntimeException ex) {
            releaseDailySmsSlot(reservation);
            throw ex;
        }
    }

    @Transactional(noRollbackFor = {BadCredentialsException.class, DisabledException.class})
    public AuthResponse verifyMobileOtp(String phoneNumber, String otp) {
        String canonical = normalizePhone(phoneNumber);
        MobileOtpToken token = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(canonical).stream()
                .filter(candidate -> candidate.getUserId() == null
                        && (candidate.getPurpose() == null || MobileOtpToken.PURPOSE_LOGIN.equals(candidate.getPurpose())))
                .findFirst()
                .orElseThrow(() -> new BadCredentialsException("No active OTP request"));
        LocalDateTime now = LocalDateTime.now(clock);
        if (token.getExpiry() == null || !token.getExpiry().isAfter(now)) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(canonical);
            throw new BadCredentialsException("OTP has expired. Please request a new one.");
        }
        if (token.getAttempts() >= maxOtpAttempts) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(canonical);
            throw new BadCredentialsException("Too many invalid attempts. Please request a new OTP.");
        }
        if (!MessageDigest.isEqual(token.getOtpHash().getBytes(StandardCharsets.UTF_8),
                hmacSha256Otp(canonical, otp == null ? "" : otp.trim()).getBytes(StandardCharsets.UTF_8))) {
            mobileOtpTokenRepository.incrementFailedAttempts(token.getId(), maxOtpAttempts);
            int remaining = maxOtpAttempts - token.getAttempts() - 1;
            throw new BadCredentialsException(remaining > 0
                    ? "Invalid OTP code. " + remaining + " attempt(s) remaining."
                    : "Too many invalid attempts. Please request a new OTP.");
        }
        if (mobileOtpTokenRepository.consumeValidOtp(token.getId(), maxOtpAttempts, now) != 1) {
            throw new BadCredentialsException("OTP is no longer valid. Please request a new one.");
        }
        mobileOtpTokenRepository.invalidateActiveTokensForPhone(canonical);

        User user = userRepository.findByPhoneNumber(canonical).orElse(null);
        if (user != null && !user.isEnabled()) {
            throw new DisabledException("Account is disabled");
        }
        if (user == null) {
            user = User.builder().email("phone_" + canonical.substring(1) + "@phone.campusjob.local")
                    .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                    .role(User.Role.STUDENT).enabled(true).phoneNumber(canonical).phoneVerified(true)
                    .emailVerified(Boolean.TRUE).onboardingCompleted(Boolean.TRUE).build();
        }
        user.setPhoneNumber(canonical);
        user.setPendingPhoneNumber(null);
        user.setPhoneVerified(true);
        user.setOnboardingCompleted(Boolean.TRUE);
        userRepository.save(user);
        return AuthResponse.builder().token(jwtUtil.generateToken(AppUserDetails.from(user))).role(user.getRole().name())
                .message("Mobile verification successful").phoneVerified(true).requiresPhoneOnboarding(false).build();
    }

    @Transactional
    public AuthResponse completePhoneOnboarding(String email, String phoneNumber) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail).orElseThrow();
        if (!user.isEnabled() || user.isDemoData()) {
            throw new DisabledException("Account is disabled");
        }
        if (!Boolean.TRUE.equals(user.getEmailVerified()) || !user.isPhoneOnboardingRequired()) {
            throw new IllegalArgumentException("Phone onboarding is not available for this account.");
        }
        String canonical = normalizePhone(phoneNumber);
        ensurePhoneAvailable(canonical, user.getId());
        user.setPendingPhoneNumber(canonical);
        userRepository.save(user);
        String message = dispatchOtp(canonical, MobileOtpToken.PURPOSE_PHONE_ONBOARDING, user.getId());
        return AuthResponse.builder().role(user.getRole().name()).message(message)
                .requiresPhoneOnboarding(true).phoneVerified(false).pendingPhoneNumber(canonical).build();
    }

    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public AuthResponse verifyPhoneOnboardingOtp(Long userId, String phoneNumber, String otp) {
        String canonical = normalizePhone(phoneNumber);
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new IllegalArgumentException("Phone onboarding is not available for this account."));
        if (!user.isEnabled() || !Boolean.TRUE.equals(user.getEmailVerified())
                || !user.isPhoneOnboardingRequired() || !canonical.equals(user.getPendingPhoneNumber())) {
            throw new IllegalArgumentException("Phone onboarding is not available for this account.");
        }
        MobileOtpToken token = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(canonical).stream()
                .filter(candidate -> userId.equals(candidate.getUserId())
                        && MobileOtpToken.PURPOSE_PHONE_ONBOARDING.equals(candidate.getPurpose()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No active OTP request"));
        LocalDateTime now = LocalDateTime.now(clock);
        if (token.getExpiry() == null || !token.getExpiry().isAfter(now) || token.getAttempts() >= 5) {
            throw new IllegalArgumentException("OTP has expired");
        }
        if (!MessageDigest.isEqual(token.getOtpHash().getBytes(StandardCharsets.UTF_8),
                hmacSha256Otp(canonical, otp).getBytes(StandardCharsets.UTF_8))) {
            mobileOtpTokenRepository.incrementFailedAttempts(token.getId(), 5);
            throw new IllegalArgumentException("Invalid OTP");
        }
        if (mobileOtpTokenRepository.consumeValidOtp(token.getId(), 5, now) != 1) {
            throw new IllegalArgumentException("OTP has expired");
        }
        ensurePhoneAvailable(canonical, userId);
        mobileOtpTokenRepository.invalidateOtherActiveTokensForPhone(canonical, token.getId());
        user.setPhoneNumber(canonical);
        user.setPendingPhoneNumber(null);
        user.setPhoneVerified(true);
        user.setOnboardingCompleted(true);
        userRepository.save(user);
        return AuthResponse.builder().token(jwtUtil.generateToken(AppUserDetails.from(user)))
                .role(user.getRole().name()).message("Mobile verification successful")
                .phoneVerified(true).requiresPhoneOnboarding(false).phoneNumber(canonical).build();
    }

    public AuthResponse completePhoneOnboarding(String phoneNumber) {
        throw new IllegalArgumentException("Authenticated onboarding session is required");
    }

    private void ensurePhoneAvailable(String canonical, Long userId) {
        userRepository.findByPhoneNumber(canonical).ifPresent(owner -> {
            if (owner.isPhoneVerified() && !owner.getId().equals(userId)) {
                throw new PhoneAlreadyRegisteredException("This mobile number is already registered with another account.");
            }
        });
    }

    public String hmacSha256Otp(String normalizedPhone, String rawOtp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(("mobile-otp:" + otpHashSecret).getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return bytesToHex(mac.doFinal((normalizedPhone + ":" + rawOtp).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new ServiceUnavailableException("Mobile OTP service is currently unavailable.");
        }
    }

    public int getDailySmsSentCountForDate(LocalDate date) {
        AtomicInteger count = dailySmsReservations.get(date);
        return count == null ? 0 : count.get();
    }

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    private DailySmsReservation reserveDailySmsSlot() {
        LocalDate date = LocalDate.now(clock.withZone(ZoneId.of("UTC")));
        AtomicInteger count = dailySmsReservations.computeIfAbsent(date, ignored -> new AtomicInteger());
        while (true) {
            int current = count.get();
            if (current >= dailySmsLimit) {
                throw new RateLimitExceededException("Too many OTP requests today.", 60);
            }
            if (count.compareAndSet(current, current + 1)) return new DailySmsReservation(date);
        }
    }

    public void releaseDailySmsSlot(DailySmsReservation reservation) {
        if (reservation == null) return;
        AtomicInteger count = dailySmsReservations.get(reservation.date());
        if (count == null) return;
        count.updateAndGet(current -> Math.max(0, current - 1));
        if (count.get() == 0) dailySmsReservations.remove(reservation.date(), count);
    }

    private static LocalDateTime latestCreatedAt(MobileOtpToken first, MobileOtpToken second) {
        LocalDateTime firstCreatedAt = first == null ? null : first.getCreatedAt();
        LocalDateTime secondCreatedAt = second == null ? null : second.getCreatedAt();
        if (firstCreatedAt == null) return secondCreatedAt;
        if (secondCreatedAt == null) return firstCreatedAt;
        return firstCreatedAt.isAfter(secondCreatedAt) ? firstCreatedAt : secondCreatedAt;
    }

    private String normalizePhone(String raw) {
        String canonical = PhoneNumberNormalizer.normalize(raw);
        List<String> allowed = Arrays.stream(allowedCountryCodes == null ? new String[]{"+91"} : allowedCountryCodes.split(","))
                .map(String::trim).filter(v -> !v.isEmpty()).toList();
        if (!PhoneNumberNormalizer.matchesAllowedCountry(canonical, allowed)) {
            throw new IllegalArgumentException("Mobile OTP is not supported for this country code.");
        }
        return canonical;
    }

    public String normalizePhoneNumber(String raw) {
        return normalizePhone(raw);
    }

    private byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        new SecureRandom().nextBytes(bytes);
        return bytes;
    }

    private String sha256(String value) {
        try {
            return bytesToHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable");
        }
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format("%02x", value & 0xff));
        return out.toString();
    }
}
