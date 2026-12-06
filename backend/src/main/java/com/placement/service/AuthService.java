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
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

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
                null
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
            EmailVerificationTokenRepository emailVerificationTokenRepository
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

    public AuthResponse register(RegisterRequest request) {
        PasswordPolicy.validateNewPassword(request.getPassword());

        // Rate limit against mass account creation per identifier.
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase();
        if (!loginAttemptService.isRegistrationAllowed(email)) {
            throw new RateLimitExceededException(
                    "Too many registrations. Please try again later.",
                    loginAttemptService.getRegistrationRetryAfterSeconds(email)
            );
        }

        if (userRepository.existsByEmail(email) || userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email already exists");
        }

        // Prevent privilege escalation: a user must never self-assign the ADMIN role.
        String requestedRole = request.getRole() == null ? "STUDENT" : request.getRole().trim().toUpperCase();
        if (requestedRole.isBlank() || requestedRole.equals("ADMIN")) {
            requestedRole = "STUDENT";
        }

        User user = User.builder()
                .fullName(request.getFullName() != null ? request.getFullName().trim() : "")
                .email(email)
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
                .message("Registration successful. Please verify your email address before signing in.")
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase();

        // Reject login attempts for a locked account BEFORE hitting the database/auth manager.
        if (loginAttemptService.isLocked(email)) {
            long retryAfter = Math.max(1L, loginAttemptService.getLockoutRemainingSeconds(email));
            throw new RateLimitExceededException(
                    "Account temporarily locked due to too many failed attempts. Please try again later.",
                    retryAfter
            );
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword())
            );

            // Successful authentication resets any prior failed attempts.
            loginAttemptService.onSuccessfulLogin(email);

            User user = userRepository.findByEmail(email)
                    .or(() -> userRepository.findByEmailIgnoreCase(email))
                    .orElseThrow();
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

        User user = userRepository.findByEmail(normalizedEmail)
                .or(() -> userRepository.findByEmailIgnoreCase(normalizedEmail))
                .orElse(null);

        if (user != null) {
            // Existing user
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
            // New verified Google user: default to STUDENT, never ADMIN
            user = User.builder()
                    .email(normalizedEmail)
                    .fullName((fullName != null && !fullName.isBlank()) ? fullName.trim() : "Google User")
                    .password(passwordEncoder.encode(generateSecureToken()))
                    .role(User.Role.STUDENT)
                    .enabled(true)
                    .emailVerified(true)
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
                .message("Google authentication successful")
                .build();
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
     */
    public String requestMobileOtp(String rawPhoneNumber) {
        String normalized = normalizePhoneNumber(rawPhoneNumber);
        LocalDateTime now = LocalDateTime.now();

        // 1. Lock any active OTP rows for this phone to serialize concurrent request/resend races.
        List<MobileOtpToken> activeTokens = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(normalized);
        MobileOtpToken latestActive = (activeTokens != null && !activeTokens.isEmpty()) ? activeTokens.get(0) : null;

        // 2. Cooldown check (must wait cooldown seconds between resends)
        if (latestActive != null && latestActive.getCreatedAt() != null) {
            LocalDateTime cooldownEnd = latestActive.getCreatedAt().plusSeconds(otpCooldownSeconds);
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

        // Invalidate older unused tokens atomically
        if (latestActive != null) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(normalized);
        }

        // 5. Generate 6-digit cryptographically secure random numeric OTP
        int numericOtp = 100000 + SECURE_RANDOM.nextInt(900000);
        String otpString = String.valueOf(numericOtp);

        // 6. Save hashed token (never store raw OTP)
        MobileOtpToken token = MobileOtpToken.builder()
                .phoneNumber(normalized)
                .otpHash(sha256(otpString))
                .expiry(now.plusMinutes(otpTtlMinutes))
                .attempts(0)
                .resendCount(nextResendCount)
                .used(false)
                .build();
        mobileOtpTokenRepository.save(token);

        // 7. Send via configured SMS service; fail safely if delivery fails in prod
        boolean delivered = smsService.sendOtp(normalized,
                "Your Campus Job verification code is " + otpString + ". Valid for " + otpTtlMinutes + " minutes.");
        if (!delivered) {
            throw new ServiceUnavailableException("Unable to dispatch verification code right now. Please try again later.");
        }

        return "OTP has been sent to your mobile number.";
    }

    /**
     * Verify mobile OTP and issue Campus Job JWT.
     *
     * <p>Preserves failed-attempt counter increments across {@link BadCredentialsException}
     * so repeated wrong OTP guesses commit to the database instead of rolling back.</p>
     */
    @Transactional(noRollbackFor = {BadCredentialsException.class, DisabledException.class})
    public AuthResponse verifyMobileOtp(String rawPhoneNumber, String rawOtp) {
        if (rawOtp == null || rawOtp.isBlank()) {
            throw new InvalidOtpException("OTP is required");
        }
        String normalized = normalizePhoneNumber(rawPhoneNumber);
        LocalDateTime now = LocalDateTime.now();

        List<MobileOtpToken> activeTokens = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(normalized);
        MobileOtpToken token = (activeTokens != null && !activeTokens.isEmpty()) ? activeTokens.get(0) : null;
        if (token == null) {
            throw new InvalidOtpException("No active OTP request found. Please request a new OTP.");
        }

        if (token.getExpiry() == null || token.getExpiry().isBefore(now)) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(normalized);
            throw new InvalidOtpException("OTP has expired. Please request a new one.");
        }

        if (token.getAttempts() >= otpMaxAttempts) {
            mobileOtpTokenRepository.invalidateActiveTokensForPhone(normalized);
            throw new InvalidOtpException("Too many invalid attempts. This OTP is no longer valid. Please request a new one.");
        }

        String inputHash = sha256(rawOtp.trim());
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

        // Resolve or create user
        User user = userRepository.findByPhoneNumber(normalized).orElse(null);

        if (user != null) {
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
                .message("Mobile authentication successful")
                .build();
    }

    /**
     * Request a password reset for the given email.
     */
    public String requestPasswordReset(String emailAddress) {
        String email = emailAddress == null ? "" : emailAddress.trim().toLowerCase();
        if (email.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }

        // Fail safely before user lookup if SMTP is unconfigured in production (preserves anti-enumeration)
        if (emailService.isProductionWithoutEmail()) {
            throw new ServiceUnavailableException("Password reset email service is currently unavailable.");
        }

        userRepository.findByEmail(email)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .filter(User::isEnabled)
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
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Phone number is required");
        }
        String cleaned = raw.replaceAll("[\\s\\-\\(\\)]", "").trim();
        if (!cleaned.startsWith("+")) {
            // Default to India (+91) if 10 digits
            if (cleaned.matches("^\\d{10}$")) {
                cleaned = "+91" + cleaned;
            } else {
                cleaned = "+" + cleaned;
            }
        }
        if (!cleaned.matches("^\\+[1-9]\\d{7,14}$")) {
            throw new IllegalArgumentException("Invalid phone number format. Must be E.164 (e.g. +919876543210)");
        }
        return cleaned;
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
