package com.placement.controller;

import com.placement.dto.AuthResponse;
import com.placement.dto.FirebaseLoginRequest;
import com.placement.dto.ForgotPasswordRequest;
import com.placement.dto.LoginRequest;
import com.placement.dto.MobileOtpRequest;
import com.placement.dto.MobileOtpVerifyRequest;
import com.placement.dto.RegisterRequest;
import com.placement.dto.ResendVerificationRequest;
import com.placement.dto.ResetPasswordRequest;
import com.placement.dto.VerifyEmailRequest;
import com.placement.config.JwtUtil;
import com.placement.security.ClientIpResolver;
import com.placement.entity.User;
import com.placement.repository.UserRepository;
import com.placement.service.AuthRateLimitService;
import com.placement.service.FirebaseTokenVerifier;
import com.placement.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.ResponseEntity;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final FirebaseTokenVerifier firebaseTokenVerifier;
    private final AuthRateLimitService authRateLimitService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        authRateLimitService.checkRegistrationIpLimit(clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        authRateLimitService.checkLoginIpLimit(clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<AuthResponse> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request, HttpServletRequest httpRequest) {
        String clientIp = clientIpResolver.resolve(httpRequest);
        authRateLimitService.checkVerifyEmailLimit(clientIp);
        try {
            return ResponseEntity.ok(authService.verifyEmail(request.getToken()));
        } catch (IllegalArgumentException ex) {
            authRateLimitService.recordInvalidVerifyEmailAttempt(clientIp);
            throw ex;
        }
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<AuthResponse> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request, HttpServletRequest httpRequest) {
        authRateLimitService.checkResendVerificationLimit(clientIpResolver.resolve(httpRequest), request.getEmail());
        return ResponseEntity.ok(AuthResponse.builder()
                .message(authService.resendVerificationEmail(request.getEmail())).build());
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<AuthResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest httpRequest) {
        authRateLimitService.checkForgotPasswordLimit(clientIpResolver.resolve(httpRequest), request.getEmail());
        return ResponseEntity.ok(AuthResponse.builder()
                .message(authService.requestPasswordReset(request.getEmail())).build());
    }

    @PostMapping("/reset-password")
    public ResponseEntity<AuthResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request, HttpServletRequest httpRequest) {
        authRateLimitService.checkResetPasswordIpLimit(clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok(AuthResponse.builder()
                .message(authService.resetPassword(request.getToken(), request.getNewPassword())).build());
    }

    @PostMapping("/mobile/request-otp")
    public ResponseEntity<AuthResponse> requestMobileOtp(
            @Valid @RequestBody MobileOtpRequest request, HttpServletRequest httpRequest) {
        authRateLimitService.checkOtpRequestIpLimit(clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok(AuthResponse.builder()
                .message(authService.requestMobileOtp(request.getPhoneNumber())).build());
    }

    @PostMapping("/mobile/verify-otp")
    public ResponseEntity<AuthResponse> verifyMobileOtp(
            @Valid @RequestBody MobileOtpVerifyRequest request, HttpServletRequest httpRequest) {
        String normalizedPhone = authService.normalizePhoneNumber(request.getPhoneNumber());
        authRateLimitService.checkOtpVerifyLimit(clientIpResolver.resolve(httpRequest), normalizedPhone);
        return ResponseEntity.ok(authService.verifyMobileOtp(request.getPhoneNumber(), request.getOtp()));
    }

    @PostMapping("/firebase")
    public ResponseEntity<AuthResponse> firebase(
            @Valid @RequestBody FirebaseLoginRequest request, HttpServletRequest httpRequest) {
        authRateLimitService.checkFirebaseLoginIpLimit(clientIpResolver.resolve(httpRequest));
        FirebaseTokenVerifier.FirebaseUserData data = firebaseTokenVerifier.verifyToken(request.getIdToken());
        if (data == null || data.email() == null || data.email().isBlank() || !data.emailVerified()) {
            return ResponseEntity.status(401)
                    .body(AuthResponse.builder().message("Invalid or unverified Firebase account").build());
        }
        return ResponseEntity.ok(authService.processOAuthPostLogin(
                data.email(), data.name(), data.uid(), "FIREBASE"));
    }

    @PostMapping("/onboarding/mobile")
    public ResponseEntity<AuthResponse> completeOnboarding(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody MobileOtpRequest request, HttpServletRequest httpRequest) {
        authRateLimitService.checkOtpRequestIpLimit(clientIpResolver.resolve(httpRequest));
        User user = getOnboardingUser(authorization);
        if (user == null) return ResponseEntity.status(401).build();
        if (!user.isPhoneOnboardingRequired()) return ResponseEntity.status(403).build();
        return ResponseEntity.ok(authService.completePhoneOnboarding(user.getEmail(), request.getPhoneNumber()));
    }

    @PostMapping("/onboarding/mobile/verify-otp")
    public ResponseEntity<AuthResponse> verifyOnboardingPhone(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody MobileOtpVerifyRequest request, HttpServletRequest httpRequest) {
        String normalizedPhone = authService.normalizePhoneNumber(request.getPhoneNumber());
        authRateLimitService.checkOtpVerifyLimit(clientIpResolver.resolve(httpRequest), normalizedPhone);
        User user = getOnboardingUser(authorization);
        if (user == null) return ResponseEntity.status(401).build();
        if (!user.isPhoneOnboardingRequired()) return ResponseEntity.status(403).build();
        return ResponseEntity.ok(authService.verifyPhoneOnboardingOtp(
                user.getId(), request.getPhoneNumber(), request.getOtp()));
    }

    @GetMapping("/account/phone-status")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, Object>> accountPhoneStatus(Authentication authentication) {
        return ResponseEntity.ok(authService.getAccountPhoneStatus(
                authentication == null ? null : authentication.getName()));
    }

    @PostMapping("/account/phone/request-otp")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, String>> requestAccountPhoneLinkOtp(
            @Valid @RequestBody MobileOtpRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkOtpRequestIpLimit(clientIpResolver.resolve(httpRequest));
        String message = authService.requestAccountPhoneLinkOtp(
                authentication == null ? null : authentication.getName(), request.getPhoneNumber());
        return ResponseEntity.ok(Map.of("message", message));
    }

    @PostMapping("/account/phone/verify-otp")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AuthResponse> verifyAccountPhoneLinkOtp(
            @Valid @RequestBody MobileOtpVerifyRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        String normalizedPhone = authService.normalizePhoneNumber(request.getPhoneNumber());
        authRateLimitService.checkOtpVerifyLimit(clientIpResolver.resolve(httpRequest), normalizedPhone);
        return ResponseEntity.ok(authService.verifyAccountPhoneLinkOtp(
                authentication == null ? null : authentication.getName(),
                request.getPhoneNumber(), request.getOtp()));
    }

    private User getOnboardingUser(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return null;
        String token = authorization.substring(7);
        String email;
        try {
            email = jwtUtil.extractUsername(token);
        } catch (RuntimeException ex) {
            return null;
        }
        if (!jwtUtil.validateOnboardingToken(token, email)) return null;
        Long userId = jwtUtil.extractOnboardingUserId(token);
        User user = userRepository.findByEmailIgnoreCase(email)
                .or(() -> userRepository.findByEmail(email))
                .orElse(null);
        if (user == null || userId == null || !userId.equals(user.getId())
                || !user.isEnabled() || !Boolean.TRUE.equals(user.getEmailVerified())) {
            return null;
        }
        return user;
    }
}
