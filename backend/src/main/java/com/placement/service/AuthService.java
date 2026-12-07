package com.placement.service;

import com.placement.config.AppUserDetails;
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
import com.placement.exception.InvalidOtpException;
import com.placement.exception.RateLimitExceededException;
import com.placement.exception.ServiceUnavailableException;
import com.placement.repository.EmailVerificationTokenRepository;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import com.placement.repository.UserRepository;
import com.placement.validation.PasswordPolicy;
import com.placement.validation.PhoneNumberNormalizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

@Service
@Transactional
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
    private final TransactionTemplate otpRequiresNewTx;
    private final OtpDispatchCoordinator otpDispatchCoordinator;
    private final Clock clock;

    private static final int PHONE_LOCK_STRIPES = 1024;
    private final ReentrantLock[] phoneLockStripes = createPhoneLockStripes();
    private final Object dailySmsQuotaLock = new Object();
    private LocalDate dailySmsQuotaDate;
    private int dailySmsSentCount = 0;

    /**
     * Immutable reservation token binding a reserved daily SMS slot to the exact UTC date
     * on which it was acquired so refunds never decrement a subsequent day's counter.
     */
    record DailySmsReservation(LocalDate reservedUtcDate) {
    }

    /**
     * Backward-compatible constructors for unit tests.
     */
    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtUtil jwtUtil,
            LoginAttemptService loginAttemptService,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailService emailService,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            SmsService smsService
    ) {
        this(
                userRepository,
                passwordEncoder,
                authenticationManager,
                jwtUtil,
                loginAttemptService,
                passwordResetTokenRepository,
                emailService,
                mobileOtpTokenRepository,
                smsService,
                null,
                null,
                null
        );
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
            ApplicationEventPublisher eventPublisher
    ) {
        this(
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
                null,
                null
        );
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
            EmailVerificationTokenRepository emailVerificationTokenRepository
    ) {
        this(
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
                emailVerificationTokenRepository,
                null
        );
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
            PlatformTransactionManager transactionManager
    ) {
        this(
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
                emailVerificationTokenRepository,
                transactionManager,
                null,
                Clock.systemUTC()
        );
    }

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
            PlatformTransactionManager transactionManager,
            OtpDispatchCoordinator otpDispatchCoordinator
    ) {
        this(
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
                emailVerificationTokenRepository,
                transactionManager,
                otpDispatchCoordinator,
                Clock.systemUTC()
        );
    }

    AuthService(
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
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this(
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
                emailVerificationTokenRepository,
                transactionManager,
                null,
                clock
        );
    }

    AuthService(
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
            PlatformTransactionManager transactionManager,
            OtpDispatchCoordinator otpDispatchCoordinator,
            Clock clock
    ) {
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
        this.clock = clock != null ? clock : Clock.systemUTC();
        this.dailySmsQuotaDate = LocalDate.now(this.clock.withZone(ZoneOffset.UTC));
        if (transactionManager != null) {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.otpRequiresNewTx = template;
        } else {
            this.otpRequiresNewTx = null;
        }
    }

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Value("${app.password-reset.token-ttl-minutes:30}")
    private int tokenTtlMinutes = 30;

    @Value("${app.email-verification.token-ttl-hours:24}")
    private int emailVerificationTtlHours = 24;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl = "http://localhost:3000";

    @Value("${app.otp.ttl-minutes:5}")
    private int otpTtlMinutes = 5;

    @Value("${app.otp.cooldown-seconds:60}")
    private int otpCooldownSeconds = 60;

    @Value("${app.otp.max-attempts:3}")
    private int otpMaxAttempts = 3;

    @Value("${app.otp.max-requests-per-hour:5}")
    private int otpMaxRequestsPerHour = 5;

    @Value("${app.otp.max-resends:3}")
    private int otpMaxResends = 3;

    @Value("${app.otp.hash-secret:}")
    private String otpHashSecret = "";

    @Value("${app.otp.allowed-country-codes:+91}")
    private String allowedCountryCodes = "+91";

    /**
     * In-JVM daily SMS dispatch ceiling per UTC day.
     * {@code 0} disables SMS dispatch; negative values fail closed.
     * Note: resets on JVM restart and is not shared across multiple replicas.
     */
    @Value("${app.otp.daily-sms-limit:100}")
    private int dailySmsLimit = 100;

    public AuthResponse register(RegisterRequest request) {
        PasswordPolicy.validateNewPassword(request.getPassword());

        // Rate limit against mass account creation per identifier.
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase();
        if (email.endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN)) {
            throw new IllegalArgumentException("Demonstration email addresses cannot be used for public registration.");
        }
        if (!loginAttemptService.isRegistrationAllowed(email)) {
            throw new RateLimitExceededException(
                    "Too many registrations. Please try again later.",
                    loginAttemptService.getRegistrationRetryAfterSeconds(email)
            );
        }

        if (userRepository.existsByEmail(email) || userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email already exists");
        }

        // Mandatory mobile number validation & normalization (stored ONLY as unverified pending contact).
        String normalizedPhone = normalizePhoneNumber(request.getPhoneNumber());
        validateAllowedCountryCode(normalizedPhone);
        if (userRepository.existsByPhoneNumber(normalizedPhone)) {
            throw new IllegalStateException("This mobile number is already registered with another account.");
        }

        // Prevent privilege escalation: a user must never self-assign the ADMIN role.
        String requestedRole = request.getRole() == null ? "STUDENT" : request.getRole().trim().toUpperCase();
        if (requestedRole.isBlank() || requestedRole.equals("ADMIN")) {
            requestedRole = "STUDENT";
        }

        User user = User.builder()
                .fullName(request.getFullName() != null ? request.getFullName().trim() : "")
                .email(email)
                .phoneNumber(null)
                .pendingPhoneNumber(normalizedPhone)
                .phoneVerified(false)
                .onboardingCompleted(Boolean.TRUE)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(User.Role.valueOf(requestedRole))
                .enabled(true)
                .emailVerified(false)
                .build();

        User persisted = userRepository.save(user);
        User targetUser = persisted != null ? persisted : user;
        issueAndPublishVerificationEmail(targetUser);

        return AuthResponse.builder()
                .token(null)
                .role(targetUser.getRole().name())
                .requiresEmailVerification(true)
                .requiresPhoneOnboarding(false)
                .phoneVerified(false)
                .pendingPhoneNumber(normalizedPhone)
                .message("Registration successful. Please verify your email address before signing in.")
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase();
        if (email.endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN)) {
            throw new DisabledException("Demonstration accounts cannot authenticate.");
        }

        // Reject login attempts for a locked account BEFORE hitting the database/auth manager.
        if (loginAttemptService.isLocked(email)) {
            long retryAfter = Math.max(1L, loginAttemptService.getLockoutRemainingSeconds(email));
            throw new RateLimitExceededException(
                    "Account temporarily locked due to too many failed attempts. Please try again later.",
                    retryAfter
            );
        }

        userRepository.findByEmail(email)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .ifPresent(existing -> {
                    if (existing.isDemoData()) {
                        throw new DisabledException("Demonstration accounts cannot authenticate.");
                    }
                });

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword())
            );

            // Successful authentication resets any prior failed attempts.
            loginAttemptService.onSuccessfulLogin(email);

            User user = userRepository.findByEmail(email)
                    .or(() -> userRepository.findByEmailIgnoreCase(email))
                    .orElseThrow();
            if (user.isDemoData()) {
                throw new DisabledException("Demonstration accounts cannot authenticate.");
            }
            if (user.isEmailVerificationPending()) {
                throw new EmailNotVerifiedException(
                        "Please verify your email address before signing in. You can request a new verification email.");
            }
            UserDetails userDetails = AppUserDetails.from(user);

            String token = jwtUtil.generateToken(userDetails);
            return AuthResponse.builder()
                    .token(token)
                    .role(user.getRole().name())
                    .requiresEmailVerification(false)
                    .requiresPhoneOnboarding(user.isPhoneOnboardingRequired())
                    .phoneVerified(user.isPhoneVerified())
                    .phoneNumber(user.getPhoneNumber())
                    .pendingPhoneNumber(user.getPendingPhoneNumber())
                    .message("Login successful")
                    .build();
        } catch (AuthenticationException ex) {
            loginAttemptService.onFailedAttempt(email);
            throw ex;
        }
    }

    /**
     * Process Google OAuth / OIDC verified identity.
     */
    public AuthResponse processOAuthPostLogin(String email, String fullName, String providerId, String provider) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required for OAuth login");
        }
        String normalizedEmail = email.trim().toLowerCase();
        if (normalizedEmail.endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN)) {
            throw new DisabledException("Demonstration accounts cannot authenticate.");
        }

        User user = userRepository.findByEmail(normalizedEmail)
                .or(() -> userRepository.findByEmailIgnoreCase(normalizedEmail))
                .orElse(null);

        if (user != null) {
            // Existing user
            if (user.isDemoData()) {
                throw new DisabledException("Demonstration accounts cannot authenticate.");
            }
            if (!user.isEnabled()) {
                throw new DisabledException("Account is disabled. Please contact administrator.");
            }
            // Preserve existing role (STUDENT, RECRUITER, ADMIN). Never overwrite.
            boolean changed = false;
            if ((user.getFullName() == null || user.getFullName().isBlank()) && fullName != null && !fullName.isBlank()) {
                user.setFullName(fullName.trim());
                changed = true;
            }
            if (user.isEmailVerificationPending()) {
                user.setEmailVerified(true);
                changed = true;
                if (emailVerificationTokenRepository != null && user.getId() != null) {
                    emailVerificationTokenRepository.invalidateAllUnusedForUser(user.getId());
                }
            }
            if (changed) {
                userRepository.save(user);
            }
        } else {
            // New verified Google user: default to STUDENT, never ADMIN.
            // Requires mandatory mobile number onboarding before portal access.
            user = User.builder()
                    .email(normalizedEmail)
                    .fullName((fullName != null && !fullName.isBlank()) ? fullName.trim() : "Google User")
                    .password(passwordEncoder.encode(generateSecureToken()))
                    .role(User.Role.STUDENT)
                    .enabled(true)
                    .emailVerified(true)
                    .phoneNumber(null)
                    .pendingPhoneNumber(null)
                    .phoneVerified(false)
                    .onboardingCompleted(Boolean.FALSE)
                    .build();
            User persisted = userRepository.save(user);
            user = persisted != null ? persisted : user;
            publishWelcomeEventIfEligible(user);
        }

        UserDetails userDetails = AppUserDetails.from(user);

        String token = jwtUtil.generateToken(userDetails);
        return AuthResponse.builder()
                .token(token)
                .role(user.getRole().name())
                .requiresEmailVerification(false)
                .requiresPhoneOnboarding(user.isPhoneOnboardingRequired())
                .phoneVerified(user.isPhoneVerified())
                .phoneNumber(user.getPhoneNumber())
                .pendingPhoneNumber(user.getPendingPhoneNumber())
                .message("Google authentication successful")
                .build();
    }

    /**
     * Completes mandatory mobile number collection for a newly onboarded authenticated user
     * (e.g. first-time Google sign-in). Stores the number as unverified {@code pendingPhoneNumber}
     * without marking {@code phoneVerified=true} or enabling unverified OTP login.
     */
    public AuthResponse completePhoneOnboarding(String authenticatedEmail, String rawPhoneNumber) {
        User user = resolveEnabledUserByEmail(authenticatedEmail);
        String normalized = normalizePhoneNumber(rawPhoneNumber);
        validateAllowedCountryCode(normalized);

        userRepository.findByPhoneNumber(normalized).ifPresent(existingOwner -> {
            if (!existingOwner.getId().equals(user.getId())) {
                throw new IllegalStateException("This mobile number is already registered with another account.");
            }
        });

        boolean alreadyVerifiedSame = user.isPhoneVerified() && normalized.equals(user.getPhoneNumber());
        if (!alreadyVerifiedSame) {
            user.setPendingPhoneNumber(normalized);
        }
        user.setOnboardingCompleted(Boolean.TRUE);
        userRepository.save(user);

        return AuthResponse.builder()
                .token(null)
                .role(user.getRole().name())
                .requiresEmailVerification(false)
                .requiresPhoneOnboarding(false)
                .phoneVerified(user.isPhoneVerified())
                .phoneNumber(user.getPhoneNumber())
                .pendingPhoneNumber(user.getPendingPhoneNumber())
                .message("Mobile number saved to your account.")
                .build();
    }

    /**
     * Returns authenticated user's mobile onboarding and verification status without exposing sensitive fields.
     */
    public java.util.Map<String, Object> getAccountPhoneStatus(String authenticatedEmail) {
        User user = resolveEnabledUserByEmail(authenticatedEmail);
        boolean smsAvailable = otpHashSecret != null && !otpHashSecret.isBlank()
                && dailySmsLimit > 0
                && smsService != null && smsService.isDispatchAvailable();
        java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("email", user.getEmail());
        payload.put("role", user.getRole().name());
        payload.put("phoneNumber", user.getPhoneNumber());
        payload.put("pendingPhoneNumber", user.getPendingPhoneNumber());
        payload.put("phoneVerified", user.isPhoneVerified());
        payload.put("requiresPhoneOnboarding", user.isPhoneOnboardingRequired());
        payload.put("smsAvailable", smsAvailable);
        return payload;
    }

    private User resolveEnabledUserByEmail(String emailAddress) {
        String cleanEmail = emailAddress == null ? "" : emailAddress.trim().toLowerCase();
        if (cleanEmail.isBlank()) {
            throw new BadCredentialsException("Authentication required");
        }
        User user = userRepository.findByEmail(cleanEmail)
                .or(() -> userRepository.findByEmailIgnoreCase(cleanEmail))
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        if (user.isDemoData() || cleanEmail.endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN)) {
            throw new DisabledException("Demonstration accounts cannot authenticate.");
        }
        if (!user.isEnabled()) {
            throw new DisabledException("Account is disabled. Please contact administrator.");
        }
        return user;
    }

    /**
     * Verify a student/recruiter email address using a single-use token, marking the account verified
     * and dispatching the role-specific welcome email once after commit.
     */
    public String verifyEmail(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Verification token is required.");
        }
        if (emailVerificationTokenRepository == null) {
            throw new IllegalStateException("Email verification token storage is not configured.");
        }

        String tokenHash = sha256(rawToken.trim());
        LocalDateTime now = LocalDateTime.now();

        EmailVerificationToken token = emailVerificationTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElse(null);

        if (token == null) {
            throw new IllegalArgumentException("Invalid or expired verification token.");
        }
        if (token.isUsed()) {
            throw new IllegalArgumentException(
                    "This verification link has already been used. Please sign in or request a new verification email.");
        }
        if (token.getExpiry() == null || !token.getExpiry().isAfter(now)) {
            throw new IllegalArgumentException(
                    "This verification link has expired. Please request a new verification email.");
        }

        int consumed = emailVerificationTokenRepository.consumeValidToken(tokenHash, now);
        if (consumed != 1) {
            throw new IllegalArgumentException(
                    "This verification link has already been used or has expired.");
        }

        Long userId = token.getUser() != null ? token.getUser().getId() : null;
        User user = userId != null
                ? userRepository.findById(userId).orElseThrow(() -> new IllegalArgumentException("Invalid or expired verification token."))
                : token.getUser();
        if (user == null) {
            throw new IllegalArgumentException("Invalid or expired verification token.");
        }

        boolean transitionedFromPending = user.isEmailVerificationPending();
        if (transitionedFromPending) {
            user.setEmailVerified(true);
            userRepository.save(user);
        }
        if (user.getId() != null) {
            emailVerificationTokenRepository.invalidateAllUnusedForUser(user.getId());
        }
        if (transitionedFromPending) {
            publishEmailVerifiedWelcomeEventIfEligible(user);
        }

        return "Your email address has been verified successfully. You can now log in.";
    }

    /**
     * Resend an email verification link for pending STUDENT/RECRUITER accounts using an anti-enumeration response.
     */
    public String resendVerification(String emailAddress) {
        final String genericMessage =
                "If an account requires email verification, a verification email has been sent.";
        String email = emailAddress == null ? "" : emailAddress.trim().toLowerCase();
        if (email.isBlank()) {
            return genericMessage;
        }

        userRepository.findByEmail(email)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .filter(u -> !u.isDemoData())
                .filter(User::isEnabled)
                .filter(User::isEmailVerificationPending)
                .filter(u -> WelcomeEmailEventListener.isSupportedAccount(u.getRole(), u.getEmail()))
                .ifPresent(this::issueAndPublishVerificationEmail);

        return genericMessage;
    }

    private void issueAndPublishVerificationEmail(User user) {
        if (user == null || !WelcomeEmailEventListener.isSupportedAccount(user.getRole(), user.getEmail())) {
            return;
        }
        String normalizedEmail = user.getEmail().trim().toLowerCase();
        String rawToken = generateVerificationRawToken();
        if (emailVerificationTokenRepository != null) {
            if (user.getId() != null) {
                emailVerificationTokenRepository.invalidateAllUnusedForUser(user.getId());
            }
            int ttlHours = Math.max(1, emailVerificationTtlHours);
            EmailVerificationToken tokenEntity = EmailVerificationToken.builder()
                    .tokenHash(sha256(rawToken))
                    .user(user)
                    .expiry(LocalDateTime.now().plusHours(ttlHours))
                    .used(false)
                    .build();
            emailVerificationTokenRepository.save(tokenEntity);
        }
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new VerificationEmailRequestedEvent(
                    user.getId(),
                    normalizedEmail,
                    user.getFullName(),
                    user.getRole(),
                    rawToken,
                    Math.max(1, emailVerificationTtlHours)
            ));
        }
    }

    private void publishEmailVerifiedWelcomeEventIfEligible(User user) {
        if (eventPublisher == null || user == null) {
            return;
        }
        if (!WelcomeEmailEventListener.isSupportedAccount(user.getRole(), user.getEmail())) {
            return;
        }
        eventPublisher.publishEvent(new UserEmailVerifiedEvent(
                user.getId(),
                user.getEmail().trim().toLowerCase(),
                user.getFullName(),
                user.getRole()
        ));
    }

    private String generateVerificationRawToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void publishWelcomeEventIfEligible(User user) {
        if (eventPublisher == null || user == null) {
            return;
        }
        if (user.getRole() != User.Role.STUDENT && user.getRole() != User.Role.RECRUITER) {
            return;
        }
        String email = user.getEmail();
        if (email == null || email.isBlank()
                || email.trim().toLowerCase().endsWith(WelcomeEmailEventListener.SYNTHETIC_PHONE_EMAIL_DOMAIN)) {
            return;
        }
        eventPublisher.publishEvent(new UserRegisteredEvent(
                user.getId(),
                email.trim().toLowerCase(),
                user.getFullName(),
                user.getRole()
        ));
    }

    /**
     * Request a one-time password (OTP) for mobile number authentication.
     *
     * <p>Runs outside an outer class-level transaction so the bounded per-phone in-JVM
     * lock wraps the entire {@code REQUIRES_NEW} transaction (guaranteeing commit/rollback
     * completes before a peer request for the same number enters). Note: this striped lock
     * serializes requests within a single application instance only and is not a distributed
     * lock across multiple instances.</p>
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public String requestMobileOtp(String rawPhoneNumber) {
        return requestOtpInternal(rawPhoneNumber, MobileOtpToken.PURPOSE_LOGIN, null);
    }

    /**
     * Initiates authenticated mobile phone linking for the signed-in user's own account.
     * Ties the generated OTP strictly to {@code currentUser.id} and the exact normalized number,
     * blocks numbers already verified on another account, and never alters existing verified phone
     * state if SMS delivery fails.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public String requestAccountPhoneLinkOtp(String authenticatedEmail, String rawPhoneNumber) {
        User currentUser = resolveEnabledUserByEmail(authenticatedEmail);
        String normalized = normalizePhoneNumber(rawPhoneNumber);
        validateAllowedCountryCode(normalized);
        requireOtpHashSecret();
        requireSmsDispatchEnabled();

        userRepository.findByPhoneNumber(normalized).ifPresent(existingOwner -> {
            if (!existingOwner.getId().equals(currentUser.getId())) {
                throw new IllegalStateException("This mobile number is already linked to another account.");
            }
        });

        if (currentUser.isPhoneVerified() && normalized.equals(currentUser.getPhoneNumber())) {
            throw new IllegalArgumentException("This mobile number is already verified on your account.");
        }

        executeInOtpTransaction(() -> {
            User managed = userRepository.findByIdForUpdate(currentUser.getId()).orElse(currentUser);
            managed.setPendingPhoneNumber(normalized);
            userRepository.save(managed);
            return null;
        });

        return requestOtpInternal(normalized, MobileOtpToken.PURPOSE_LINK_PHONE, currentUser.getId());
    }

    private String requestOtpInternal(String rawPhoneNumber, String purpose, Long targetUserId) {
        String normalized = normalizePhoneNumber(rawPhoneNumber);
        validateAllowedCountryCode(normalized);
        requireOtpHashSecret();
        requireSmsDispatchEnabled();

        if (otpDispatchCoordinator != null) {
            OtpDispatchCoordinator.OtpPolicy policy = new OtpDispatchCoordinator.OtpPolicy(
                    otpTtlMinutes,
                    otpCooldownSeconds,
                    otpMaxRequestsPerHour,
                    otpMaxResends,
                    dailySmsLimit
            );
            return otpDispatchCoordinator.issueAndDispatchOtp(
                    normalized,
                    purpose,
                    targetUserId,
                    policy,
                    this::hmacSha256Otp
            );
        }

        ReentrantLock phoneLock = lockForPhone(normalized);
        phoneLock.lock();
        try {
            return executeInOtpTransaction(() -> dispatchMobileOtpInTransaction(normalized, purpose, targetUserId));
        } finally {
            phoneLock.unlock();
        }
    }

    private String dispatchMobileOtpInTransaction(String normalized, String purpose, Long targetUserId) {
        LocalDateTime now = LocalDateTime.now();

        // 1. Lock any active OTP rows for this phone and also check the latest token regardless
        // of 'used' status so consumed or attempt-exhausted OTPs cannot bypass resend cooldown.
        List<MobileOtpToken> activeTokens = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(normalized);
        MobileOtpToken latestActive = (activeTokens != null && !activeTokens.isEmpty()) ? activeTokens.get(0) : null;
        MobileOtpToken latestAny = mobileOtpTokenRepository.findTopByPhoneNumberOrderByCreatedAtDescIdDesc(normalized)
                .orElse(null);

        LocalDateTime mostRecentCreatedAt = latestCreatedAt(latestActive, latestAny);

        // 2. Cooldown check (must wait cooldown seconds between OTP requests, even if prior OTP was used/exhausted)
        if (mostRecentCreatedAt != null) {
            LocalDateTime cooldownEnd = mostRecentCreatedAt.plusSeconds(otpCooldownSeconds);
            if (cooldownEnd.isAfter(now)) {
                long secondsLeft = Math.max(1L, Duration.between(now, cooldownEnd).toSeconds() + 1);
                throw new RateLimitExceededException(
                        "Please wait " + secondsLeft + " seconds before requesting another OTP.",
                        secondsLeft
                );
            }
        }

        // 3. Rate limiting per phone (e.g. max 5 per hour)
        LocalDateTime oneHourAgo = now.minusHours(1);
        long requestsInLastHour = mobileOtpTokenRepository.countByPhoneNumberAndCreatedAtAfter(normalized, oneHourAgo);
        if (requestsInLastHour >= otpMaxRequestsPerHour) {
            throw new RateLimitExceededException(
                    "Too many OTP requests for this phone number. Please try again later.",
                    3600L
            );
        }

        // 4. Enforce maximum resend limit on active unverified OTP session
        int nextResendCount = 0;
        if (latestActive != null && !latestActive.isUsed()
                && latestActive.getExpiry() != null && latestActive.getExpiry().isAfter(now)) {
            nextResendCount = latestActive.getResendCount() + 1;
            if (nextResendCount > otpMaxResends) {
                long retryAfter = Math.max(60L, Duration.between(now, latestActive.getExpiry()).toSeconds() + 1);
                throw new RateLimitExceededException(
                        "Maximum OTP resend limit reached. Please try again later.",
                        retryAfter
                );
            }
        }

        // 5. Reserve daily SMS ceiling BEFORE invalidating existing tokens or saving a new OTP.
        // Fails closed for dailySmsLimit <= 0 and refunds strictly on the reserved UTC date upon failure.
        DailySmsReservation quotaReservation = reserveDailySmsSlot();

        try {
            // Invalidate older unused tokens atomically
            if (latestActive != null) {
                mobileOtpTokenRepository.invalidateActiveTokensForPhone(normalized);
            }

            // 6. Generate 6-digit cryptographically secure random numeric OTP
            int numericOtp = 100000 + SECURE_RANDOM.nextInt(900000);
            String otpString = String.valueOf(numericOtp);

            // 7. Save HMAC-SHA256 hashed token (never store raw OTP)
            MobileOtpToken token = MobileOtpToken.builder()
                    .phoneNumber(normalized)
                    .userId(targetUserId)
                    .purpose(purpose)
                    .otpHash(hmacSha256Otp(normalized, otpString))
                    .expiry(now.plusMinutes(otpTtlMinutes))
                    .attempts(0)
                    .resendCount(nextResendCount)
                    .used(false)
                    .build();
            mobileOtpTokenRepository.save(token);

            // 8. Dispatch via configured SMS service; refund quota slot on failure.
            boolean delivered = smsService.sendOtp(normalized,
                    "Your Campus Job verification code is " + otpString + ". Valid for " + otpTtlMinutes + " minutes.");
            if (!delivered) {
                throw new ServiceUnavailableException("Unable to dispatch verification code right now. Please try again later.");
            }
            return "OTP has been sent to your mobile number.";
        } catch (ServiceUnavailableException ex) {
            releaseDailySmsSlot(quotaReservation);
            throw ex;
        } catch (RuntimeException ex) {
            releaseDailySmsSlot(quotaReservation);
            throw new ServiceUnavailableException("Unable to dispatch verification code right now. Please try again later.");
        }
    }

    /**
     * Verify mobile OTP and issue Campus Job JWT.
     *
     * <p>Preserves failed-attempt counter increments across {@link BadCredentialsException}
     * so repeated wrong OTP guesses commit to the database instead of rolling back.</p>
     */
    @Transactional(noRollbackFor = {BadCredentialsException.class, DisabledException.class})
    public AuthResponse verifyMobileOtp(String rawPhoneNumber, String rawOtp) {
        String normalized = normalizePhoneNumber(rawPhoneNumber);
        validateAndConsumeOtpToken(normalized, rawOtp, MobileOtpToken.PURPOSE_LOGIN, null);

        // Resolve or create user
        User user = userRepository.findByPhoneNumber(normalized).orElse(null);

        if (user != null) {
            if (user.isDemoData()) {
                throw new DisabledException("Demonstration accounts cannot authenticate.");
            }
            if (!user.isEnabled()) {
                throw new DisabledException("Account is disabled. Please contact administrator.");
            }
            user.setPhoneVerified(true);
            userRepository.save(user);
        } else {
            // New user via Mobile OTP: default role is STUDENT, never ADMIN
            String syntheticEmail = "phone_" + normalized.replaceAll("[^0-9]", "") + "@phone.campusjob.local";
            if (userRepository.existsByEmail(syntheticEmail)) {
                syntheticEmail = "phone_" + normalized.replaceAll("[^0-9]", "") + "_" + System.nanoTime() + "@phone.campusjob.local";
            }

            user = User.builder()
                    .phoneNumber(normalized)
                    .phoneVerified(true)
                    .onboardingCompleted(Boolean.TRUE)
                    .email(syntheticEmail)
                    .fullName("Mobile User")
                    .password(passwordEncoder.encode(generateSecureToken()))
                    .role(User.Role.STUDENT)
                    .enabled(true)
                    .build();
            userRepository.save(user);
        }

        UserDetails userDetails = AppUserDetails.from(user);

        String jwt = jwtUtil.generateToken(userDetails);
        return AuthResponse.builder()
                .token(jwt)
                .role(user.getRole().name())
                .requiresEmailVerification(false)
                .requiresPhoneOnboarding(false)
                .phoneVerified(true)
                .phoneNumber(user.getPhoneNumber())
                .pendingPhoneNumber(user.getPendingPhoneNumber())
                .message("Mobile authentication successful")
                .build();
    }

    /**
     * Verifies a phone-linking OTP for the authenticated user and atomically promotes
     * the normalized mobile number onto their account without altering roles or creating duplicates.
     */
    @Transactional(noRollbackFor = {BadCredentialsException.class, DisabledException.class})
    public AuthResponse verifyAccountPhoneLinkOtp(String authenticatedEmail, String rawPhoneNumber, String rawOtp) {
        User resolved = resolveEnabledUserByEmail(authenticatedEmail);
        String normalized = normalizePhoneNumber(rawPhoneNumber);

        validateAndConsumeOtpToken(normalized, rawOtp, MobileOtpToken.PURPOSE_LINK_PHONE, resolved.getId());

        User user = userRepository.findByIdForUpdate(resolved.getId()).orElse(resolved);
        if (!user.isEnabled()) {
            throw new DisabledException("Account is disabled. Please contact administrator.");
        }

        userRepository.findByPhoneNumber(normalized).ifPresent(existingOwner -> {
            if (!existingOwner.getId().equals(user.getId())) {
                throw new IllegalStateException("This mobile number is already linked to another account.");
            }
        });

        user.setPhoneNumber(normalized);
        user.setPhoneVerified(true);
        user.setPendingPhoneNumber(null);
        user.setOnboardingCompleted(Boolean.TRUE);
        userRepository.save(user);

        return AuthResponse.builder()
                .token(null)
                .role(user.getRole().name())
                .requiresEmailVerification(false)
                .requiresPhoneOnboarding(false)
                .phoneVerified(true)
                .phoneNumber(user.getPhoneNumber())
                .pendingPhoneNumber(null)
                .message("Mobile number verified and linked to your account.")
                .build();
    }

    private void validateAndConsumeOtpToken(String normalized, String rawOtp, String expectedPurpose, Long expectedUserId) {
        if (rawOtp == null || rawOtp.isBlank()) {
            throw new InvalidOtpException("OTP is required");
        }
        validateAllowedCountryCode(normalized);
        requireOtpHashSecret();
        LocalDateTime now = LocalDateTime.now();

        List<MobileOtpToken> activeTokens = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(normalized);
        MobileOtpToken token = (activeTokens != null && !activeTokens.isEmpty()) ? activeTokens.get(0) : null;
        if (token == null) {
            throw new InvalidOtpException("No active OTP request found. Please request a new OTP.");
        }

        boolean purposeMatches = MobileOtpToken.PURPOSE_LOGIN.equals(expectedPurpose)
                ? (token.getPurpose() == null || MobileOtpToken.PURPOSE_LOGIN.equals(token.getPurpose()))
                        && token.getUserId() == null
                : expectedPurpose.equals(token.getPurpose())
                        && expectedUserId != null
                        && expectedUserId.equals(token.getUserId());
        if (!purposeMatches) {
            throw new InvalidOtpException("No active OTP request found for this action. Please request a new OTP.");
        }

        if (token.getExpiry() == null || token.getExpiry().isBefore(now)) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(normalized);
            throw new InvalidOtpException("OTP has expired. Please request a new one.");
        }

        if (token.getAttempts() >= otpMaxAttempts) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(normalized);
            throw new InvalidOtpException("Too many invalid attempts. This OTP is no longer valid. Please request a new one.");
        }

        String inputHash = hmacSha256Otp(normalized, rawOtp.trim());
        if (!constantTimeEquals(inputHash, token.getOtpHash())) {
            mobileOtpTokenRepository.incrementFailedAttempts(token.getId(), otpMaxAttempts);
            int updatedAttempts = token.getAttempts() + 1;
            int remaining = otpMaxAttempts - updatedAttempts;
            if (remaining > 0) {
                throw new InvalidOtpException("Invalid OTP code. " + remaining + " attempt(s) remaining.");
            } else {
                throw new InvalidOtpException("Too many invalid attempts. This OTP is no longer valid. Please request a new one.");
            }
        }

        // OTP is valid - atomically consume single-use token to prevent concurrent replay
        int consumed = mobileOtpTokenRepository.consumeValidOtp(token.getId(), otpMaxAttempts, now);
        if (consumed != 1) {
            throw new InvalidOtpException("OTP is no longer valid. Please request a new one.");
        }
        mobileOtpTokenRepository.invalidateActiveTokensForPhone(normalized);
    }

    /**
     * Request a password reset for the given email.
     */
    public String requestPasswordReset(String emailAddress) {
        String email = emailAddress == null ? "" : emailAddress.trim().toLowerCase();
        if (email.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }

        // Synthetic mobile-only accounts (@phone.campusjob.local) cannot receive email;
        // return the standard anti-enumeration response without invoking SMTP.
        if (email.endsWith(WelcomeEmailEventListener.SYNTHETIC_PHONE_EMAIL_DOMAIN)
                || email.endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN)) {
            return "If that email address is registered, a password reset link has been sent.";
        }

        // Fail safely before user lookup if SMTP is unconfigured in production (preserves anti-enumeration)
        if (emailService.isProductionWithoutEmail()) {
            throw new ServiceUnavailableException("Password reset email service is currently unavailable.");
        }

        userRepository.findByEmail(email)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .filter(u -> !u.isDemoData())
                .filter(User::isEnabled)
                .filter(u -> u.getEmail() != null
                        && !u.getEmail().trim().toLowerCase().endsWith(WelcomeEmailEventListener.SYNTHETIC_PHONE_EMAIL_DOMAIN))
                .ifPresent(user -> {
                    // Invalidate any previously issued unused reset tokens for this user
                    passwordResetTokenRepository.invalidateAllUnusedForUser(user.getId());

                    String rawToken = generateSecureToken();
                    PasswordResetToken token = PasswordResetToken.builder()
                            .tokenHash(sha256(rawToken))
                            .user(user)
                            .expiry(LocalDateTime.now().plusMinutes(tokenTtlMinutes))
                            .used(false)
                            .build();
                    passwordResetTokenRepository.save(token);

                    String base = (frontendUrl == null || frontendUrl.isBlank()) ? "http://localhost:3000" : frontendUrl.replaceAll("/+$", "");
                    String resetLink = base + "/reset-password?token=" + rawToken;

                    emailService.sendPasswordResetEmail(user.getEmail(), resetLink, tokenTtlMinutes);
                });

        return "If that email address is registered, a password reset link has been sent.";
    }

    /**
     * Apply a new password using a previously issued, non-expired, single-use reset token.
     */
    public String resetPassword(String token, String newRawPassword) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token is required");
        }
        PasswordPolicy.validateNewPassword(newRawPassword);

        String tokenHash = sha256(token.trim());
        LocalDateTime now = LocalDateTime.now();

        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash)
                .filter(t -> !t.isUsed())
                .filter(t -> t.getExpiry() != null && t.getExpiry().isAfter(now))
                .orElse(null);

        if (resetToken == null || !constantTimeEquals(tokenHash, resetToken.getTokenHash())) {
            throw new IllegalArgumentException("Invalid or expired reset token");
        }

        User user = resetToken.getUser();
        if (user == null) {
            throw new IllegalArgumentException("Invalid reset token");
        }
        if (user.isDemoData() || (user.getEmail() != null
                && user.getEmail().trim().toLowerCase().endsWith(WelcomeEmailEventListener.DEMO_EMAIL_DOMAIN))) {
            throw new DisabledException("Demonstration accounts cannot authenticate or reset passwords.");
        }
        if (!user.isEnabled()) {
            throw new DisabledException("Account is disabled. Please contact administrator.");
        }

        // Atomic single-use consume prevents concurrent requests reusing the same token
        int consumed = passwordResetTokenRepository.consumeValidToken(tokenHash, now);
        if (consumed != 1) {
            throw new IllegalArgumentException("Invalid or expired reset token");
        }

        user.setPassword(passwordEncoder.encode(newRawPassword));
        user.incrementTokenVersion();
        userRepository.save(user);

        // Invalidate any remaining reset tokens belonging to this user
        passwordResetTokenRepository.invalidateAllUnusedForUser(user.getId());

        // Clear any temporary failed-login lockouts for this account
        loginAttemptService.onSuccessfulLogin(user.getEmail());

        return "Password reset successful. You can now log in with your new password.";
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }

    public String normalizePhoneNumber(String raw) {
        return PhoneNumberNormalizer.normalize(raw);
    }

    private void validateAllowedCountryCode(String canonicalPhone) {
        List<String> allowed = allowedCountryCodes == null
                ? List.of("+91")
                : Arrays.stream(allowedCountryCodes.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
        if (!PhoneNumberNormalizer.matchesAllowedCountry(canonicalPhone, allowed)) {
            throw new IllegalArgumentException("Mobile OTP is not supported for this country code.");
        }
    }

    private void requireOtpHashSecret() {
        if (otpHashSecret == null || otpHashSecret.isBlank()) {
            throw new ServiceUnavailableException("Mobile OTP service is currently unavailable.");
        }
    }

    String hmacSha256Otp(String normalizedPhone, String rawOtp) {
        requireOtpHashSecret();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(otpHashSecret.trim().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] hash = mac.doFinal(("mobile-otp:" + normalizedPhone + ":" + rawOtp).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("HmacSHA256 not available", ex);
        }
    }

    private void requireSmsDispatchEnabled() {
        if (dailySmsLimit <= 0) {
            throw new ServiceUnavailableException("Mobile OTP service is currently unavailable.");
        }
    }

    /**
     * Atomically reserves one SMS dispatch slot for the current UTC day.
     * Fails closed when {@code dailySmsLimit <= 0} (0 disables SMS dispatch; negative values are rejected)
     * and enforces the configured daily ceiling per JVM instance.
     */
    DailySmsReservation reserveDailySmsSlot() {
        requireSmsDispatchEnabled();
        synchronized (dailySmsQuotaLock) {
            requireSmsDispatchEnabled();
            ZonedDateTime nowUtc = ZonedDateTime.now(clock).withZoneSameInstant(ZoneOffset.UTC);
            LocalDate todayUtc = nowUtc.toLocalDate();
            if (!todayUtc.equals(dailySmsQuotaDate)) {
                dailySmsQuotaDate = todayUtc;
                dailySmsSentCount = 0;
            }
            if (dailySmsSentCount >= dailySmsLimit) {
                long secondsToMidnight = Math.max(
                        60L,
                        Duration.between(nowUtc, todayUtc.plusDays(1).atStartOfDay(ZoneOffset.UTC)).toSeconds()
                );
                throw new RateLimitExceededException(
                        "Daily SMS verification limit reached. Please try again later.",
                        secondsToMidnight
                );
            }
            dailySmsSentCount++;
            return new DailySmsReservation(todayUtc);
        }
    }

    /**
     * Refunds a previously reserved SMS slot only if the quota tracker is still on the exact
     * UTC date recorded inside {@code reservation}, preventing day-D failures from decrementing
     * day-(D+1) counts and clamping at zero.
     */
    void releaseDailySmsSlot(DailySmsReservation reservation) {
        if (reservation == null || reservation.reservedUtcDate() == null) {
            return;
        }
        synchronized (dailySmsQuotaLock) {
            if (reservation.reservedUtcDate().equals(dailySmsQuotaDate) && dailySmsSentCount > 0) {
                dailySmsSentCount--;
            }
        }
    }

    int getDailySmsSentCountForDate(LocalDate utcDate) {
        synchronized (dailySmsQuotaLock) {
            return utcDate != null && utcDate.equals(dailySmsQuotaDate) ? dailySmsSentCount : 0;
        }
    }

    private static LocalDateTime latestCreatedAt(MobileOtpToken a, MobileOtpToken b) {
        LocalDateTime t1 = a != null ? a.getCreatedAt() : null;
        LocalDateTime t2 = b != null ? b.getCreatedAt() : null;
        if (t1 == null) return t2;
        if (t2 == null) return t1;
        return t1.isAfter(t2) ? t1 : t2;
    }

    private <T> T executeInOtpTransaction(Supplier<T> action) {
        if (otpRequiresNewTx == null) {
            return action.get();
        }
        return otpRequiresNewTx.execute(status -> action.get());
    }

    private ReentrantLock lockForPhone(String normalizedPhone) {
        int index = (normalizedPhone.hashCode() & Integer.MAX_VALUE) % PHONE_LOCK_STRIPES;
        return phoneLockStripes[index];
    }

    private static ReentrantLock[] createPhoneLockStripes() {
        ReentrantLock[] stripes = new ReentrantLock[PHONE_LOCK_STRIPES];
        for (int i = 0; i < PHONE_LOCK_STRIPES; i++) {
            stripes[i] = new ReentrantLock();
        }
        return stripes;
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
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
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}
