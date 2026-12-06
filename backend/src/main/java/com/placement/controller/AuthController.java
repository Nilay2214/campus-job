package com.placement.controller;

import com.placement.dto.AuthResponse;
import com.placement.dto.ForgotPasswordRequest;
import com.placement.dto.LoginRequest;
import com.placement.dto.RegisterRequest;
import com.placement.dto.ResendVerificationRequest;
import com.placement.dto.ResetPasswordRequest;
import com.placement.dto.VerifyEmailRequest;
import com.placement.security.ClientIpResolver;
import com.placement.service.AuthRateLimitService;
import com.placement.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Public endpoints for user registration and login. No JWT token required.")
public class AuthController {

    private final AuthService authService;
    private final com.placement.service.FirebaseTokenVerifier firebaseTokenVerifier;
    private final AuthRateLimitService authRateLimitService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/register")
    @Operation(
            summary = "Register a new user",
            description = "Creates a new user account and returns a JWT token, role, and success message. " +
                          "This endpoint is public (no authentication required)."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Registration successful",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AuthResponse.class),
                            examples = @ExampleObject(value = "{\"token\":\"eyJhbGciOiJIUzI1NiJ9...\",\"role\":\"STUDENT\",\"message\":\"Registration successful\"}"))),
            @ApiResponse(responseCode = "400", description = "Invalid input or email already exists",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Email already exists\"}"))),
            @ApiResponse(responseCode = "401", description = "Unauthorized - not applicable for registration",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Unauthorized\",\"message\":\"Authentication required\"}")))
    })
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkRegistrationIpLimit(clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(
            summary = "Login a user",
            description = "Authenticates a user with email and password and returns a JWT token, role, and success message. " +
                          "This endpoint is public (no authentication required)."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Login successful",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AuthResponse.class),
                            examples = @ExampleObject(value = "{\"token\":\"eyJhbGciOiJIUzI1NiJ9...\",\"role\":\"STUDENT\",\"message\":\"Login successful\"}"))),
            @ApiResponse(responseCode = "400", description = "Invalid request body",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"email\":\"must not be blank\"}"))),
            @ApiResponse(responseCode = "401", description = "Invalid email or password",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Invalid email or password\"}")))
    })
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkLoginIpLimit(clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/firebase")
    @Operation(
            summary = "Firebase Google authentication",
            description = "Cryptographically verifies a Firebase ID token, enforces verified email, resolves or registers user (as STUDENT if new, or preserves existing role), checks disabled status, and returns a standard Campus Job JWT."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Firebase authentication successful",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request body or missing Firebase ID token",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"idToken\":\"Firebase ID token is required\"}"))),
            @ApiResponse(responseCode = "401", description = "Invalid/expired token, unverified email, or disabled account",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Invalid email or password\"}")))
    })
    public ResponseEntity<AuthResponse> firebaseLogin(
            @Valid @RequestBody com.placement.dto.FirebaseLoginRequest request,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkFirebaseLoginIpLimit(clientIpResolver.resolve(httpRequest));
        com.placement.service.FirebaseTokenVerifier.FirebaseUserData userData =
                firebaseTokenVerifier.verifyToken(request.getIdToken());
        if (userData == null || !userData.emailVerified()) {
            throw new BadCredentialsException("Firebase account email is not verified");
        }
        return ResponseEntity.ok(authService.processOAuthPostLogin(
                userData.email(),
                userData.name(),
                userData.uid(),
                "FIREBASE_GOOGLE"
        ));
    }

    @PostMapping("/mobile/request-otp")
    @Operation(
            summary = "Request Mobile OTP",
            description = "Sends a 6-digit OTP code to the given international phone number. Includes rate limiting and resend cooldown."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OTP request dispatched successfully",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"message\":\"OTP has been sent to your mobile number.\"}"))),
            @ApiResponse(responseCode = "400", description = "Invalid phone number format",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Invalid phone number format\"}"))),
            @ApiResponse(responseCode = "429", description = "Cooldown active or rate limit reached",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Please wait 45 seconds before requesting another OTP.\",\"retryAfterSeconds\":45}")))
    })
    public ResponseEntity<Object> requestMobileOtp(
            @Valid @RequestBody com.placement.dto.MobileOtpRequest request,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkOtpRequestIpLimit(clientIpResolver.resolve(httpRequest));
        String message = authService.requestMobileOtp(request.getPhoneNumber());
        return ResponseEntity.ok(java.util.Map.of("message", message));
    }

    @PostMapping("/mobile/verify-otp")
    @Operation(
            summary = "Verify Mobile OTP & Authenticate",
            description = "Verifies the 6-digit OTP code, registers new user as STUDENT or preserves existing role, and returns standard JWT."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "OTP verified and authenticated successfully",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request format",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Invalid phone number or OTP format\"}"))),
            @ApiResponse(responseCode = "401", description = "Invalid OTP, expired OTP, or account disabled",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Invalid OTP code. 2 attempts remaining.\"}"))),
            @ApiResponse(responseCode = "429", description = "Too many OTP verification attempts",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Too many OTP verification attempts. Please try again later.\"}")))
    })
    public ResponseEntity<AuthResponse> verifyMobileOtp(
            @Valid @RequestBody com.placement.dto.MobileOtpVerifyRequest request,
            HttpServletRequest httpRequest) {
        String normalizedPhone = authService.normalizePhoneNumber(request.getPhoneNumber());
        authRateLimitService.checkOtpVerifyLimit(clientIpResolver.resolve(httpRequest), normalizedPhone);
        return ResponseEntity.ok(authService.verifyMobileOtp(request.getPhoneNumber(), request.getOtp()));
    }

    @PostMapping("/forgot-password")
    @Operation(
            summary = "Request a password reset",
            description = "Sends a password reset token to the given email if it exists. " +
                          "Always returns a generic response to prevent user enumeration. " +
                          "This endpoint is public (no authentication required)."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Generic success message (whether or not the email exists)",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"message\":\"If that email address is registered, a password reset link has been sent.\"}"))),
            @ApiResponse(responseCode = "400", description = "Invalid request body",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"email\":\"must not be blank\"}"))),
            @ApiResponse(responseCode = "429", description = "Too many password reset requests",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Too many password reset requests. Please try again later.\"}")))
    })
    public ResponseEntity<Object> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkForgotPasswordLimit(clientIpResolver.resolve(httpRequest), request.getEmail());
        String message = authService.requestPasswordReset(request.getEmail());
        return ResponseEntity.ok(java.util.Map.of("message", message));
    }

    @PostMapping("/reset-password")
    @Operation(
            summary = "Reset password with a token",
            description = "Applies a new password using a previously issued, non-expired, single-use reset token. " +
                          "This endpoint is public (no authentication required)."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Password reset successful",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"message\":\"Password reset successful. You can now log in with your new password.\"}"))),
            @ApiResponse(responseCode = "400", description = "Invalid, expired, or already-used token; or weak password",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Invalid or expired reset token\"}"))),
            @ApiResponse(responseCode = "429", description = "Too many password reset attempts",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(example = "{\"error\":\"Too many password reset attempts. Please try again later.\"}")))
    })
    public ResponseEntity<Object> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkResetPasswordIpLimit(clientIpResolver.resolve(httpRequest));
        String message = authService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseEntity.ok(java.util.Map.of("message", message));
    }

    @PostMapping("/verify-email")
    @Operation(
            summary = "Verify a registered email address",
            description = "Validates a single-use verification token sent during registration, marks the user verified, " +
                          "and dispatches the welcome email asynchronously. Does not issue a JWT."
    )
    public ResponseEntity<Object> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request,
            HttpServletRequest httpRequest) {
        String clientIp = clientIpResolver.resolve(httpRequest);
        authRateLimitService.checkVerifyEmailLimit(clientIp);
        try {
            String message = authService.verifyEmail(request.getToken());
            return ResponseEntity.ok(java.util.Map.of(
                    "message", message,
                    "verified", true
            ));
        } catch (IllegalArgumentException ex) {
            authRateLimitService.recordInvalidVerifyEmailAttempt(clientIp);
            throw ex;
        }
    }

    @PostMapping("/resend-verification")
    @Operation(
            summary = "Resend email verification link",
            description = "Sends a fresh email verification link if the email belongs to an unverified Student or Recruiter account. " +
                          "Always returns a generic message to prevent account enumeration."
    )
    public ResponseEntity<Object> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkResendVerificationLimit(clientIpResolver.resolve(httpRequest), request.getEmail());
        String message = authService.resendVerification(request.getEmail());
        return ResponseEntity.ok(java.util.Map.of("message", message));
    }

    @PostMapping("/onboarding/mobile")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Submit mandatory mobile number to complete onboarding",
            description = "Saves a normalized unverified pending mobile number on an authenticated newly onboarded account."
    )
    public ResponseEntity<AuthResponse> completeMobileOnboarding(
            @Valid @RequestBody com.placement.dto.MobileOtpRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(authService.completePhoneOnboarding(
                authentication != null ? authentication.getName() : null,
                request.getPhoneNumber()
        ));
    }

    @GetMapping("/account/phone-status")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Get current authenticated account mobile status",
            description = "Returns verified phone, pending phone, onboarding requirement, and SMS capability for the signed-in user."
    )
    public ResponseEntity<java.util.Map<String, Object>> getAccountPhoneStatus(Authentication authentication) {
        return ResponseEntity.ok(authService.getAccountPhoneStatus(
                authentication != null ? authentication.getName() : null
        ));
    }

    @PostMapping("/account/phone/request-otp")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Request OTP to verify and link a mobile number to the signed-in account",
            description = "Stores the number as unverified pending contact and dispatches a linking OTP bound to the authenticated user."
    )
    public ResponseEntity<Object> requestAccountPhoneLinkOtp(
            @Valid @RequestBody com.placement.dto.MobileOtpRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        authRateLimitService.checkOtpRequestIpLimit(clientIpResolver.resolve(httpRequest));
        String message = authService.requestAccountPhoneLinkOtp(
                authentication != null ? authentication.getName() : null,
                request.getPhoneNumber()
        );
        return ResponseEntity.ok(java.util.Map.of("message", message));
    }

    @PostMapping("/account/phone/verify-otp")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Verify linking OTP and bind mobile number to the signed-in account",
            description = "Atomically promotes the verified mobile number onto the authenticated user's own account without altering roles."
    )
    public ResponseEntity<AuthResponse> verifyAccountPhoneLinkOtp(
            @Valid @RequestBody com.placement.dto.MobileOtpVerifyRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        String normalizedPhone = authService.normalizePhoneNumber(request.getPhoneNumber());
        authRateLimitService.checkOtpVerifyLimit(clientIpResolver.resolve(httpRequest), normalizedPhone);
        return ResponseEntity.ok(authService.verifyAccountPhoneLinkOtp(
                authentication != null ? authentication.getName() : null,
                request.getPhoneNumber(),
                request.getOtp()
        ));
    }
}
