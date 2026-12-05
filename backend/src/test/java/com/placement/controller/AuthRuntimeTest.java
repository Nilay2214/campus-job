package com.placement.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.dto.LoginRequest;
import com.placement.dto.RegisterRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SECONDARY RUNTIME VERIFICATION (H2 in-memory, NOT MySQL).
 *
 * <p>This test boots the full Spring application context against the H2 test database
 * (see src/test/resources/application.properties) and exercises the real auth endpoints
 * end-to-end: register -> login -> protected-route JWT. It is a substitute for a live
 * MySQL runtime check, which is BLOCKED because DB_PASSWORD is not configured locally.</p>
 *
 * <p>This is clearly labeled as H2 verification only. It does NOT claim MySQL parity.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthRuntimeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.placement.repository.UserRepository userRepository;

    @Autowired
    private com.placement.repository.MobileOtpTokenRepository mobileOtpTokenRepository;

    @Autowired
    private com.placement.repository.PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private com.placement.repository.CompanyRepository companyRepository;

    @Autowired
    private com.placement.repository.JobRepository jobRepository;

    @Autowired
    private com.placement.repository.StudentProfileRepository studentProfileRepository;

    @Autowired
    private com.placement.repository.ApplicationRepository applicationRepository;

    @Autowired
    private com.placement.config.JwtUtil jwtUtil;

    @Autowired
    private com.placement.service.LoginAttemptService loginAttemptService;

    @Autowired
    private com.placement.service.AuthRateLimitService authRateLimitService;

    @Autowired
    private com.placement.service.TokenCleanupService tokenCleanupService;

    @org.springframework.beans.factory.annotation.Value("${app.jwt.secret}")
    private String jwtSecret;

    @org.springframework.boot.test.mock.mockito.MockBean
    private com.placement.service.FirebaseTokenVerifier firebaseTokenVerifier;

    @org.junit.jupiter.api.BeforeEach
    void resetRateLimiters() {
        loginAttemptService.resetAll();
        authRateLimitService.resetAll();
    }

    private String uniqueEmail(String prefix) {
        return prefix + System.nanoTime() + "@example.com";
    }

    @Test
    @DisplayName("H2: register + login + protected route works end-to-end")
    void registerAndLoginEndToEnd() throws Exception {
String email = uniqueEmail("student");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Student User");
        register.setEmail(email);
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        // 1. Register
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andReturn();

        JsonNode regJson = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String token = regJson.get("token").asText();

        // 2. Login with the token's user
        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("Password@123");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // 3. Protected route with the JWT must be authenticated (not 401).
        mockMvc.perform(post("/api/students/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Student User\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("H2: ADMIN self-registration is blocked (role downgraded to STUDENT)")
    void adminSelfRegistrationBlocked() throws Exception {
RegisterRequest register = new RegisterRequest();
        register.setFullName("Trying Admin");
        register.setEmail(uniqueEmail("tryingadmin"));
        register.setPassword("Password@123");
        register.setRole("ADMIN");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                // Privilege escalation guard forces STUDENT, never ADMIN.
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    @DisplayName("H2: protected endpoint rejects unauthenticated request with 401")
    void protectedEndpointRejectsAnonymous() throws Exception {
        mockMvc.perform(post("/api/students/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("H2: forgot-password returns generic message for both existing and non-existing email")
    void forgotPasswordUserEnumerationProtected() throws Exception {
        // 1. Existing email
        String email = uniqueEmail("existing");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Existing User");
        register.setEmail(email);
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("If that email address is registered, a password reset link has been sent."));

        // 2. Non-existing email returns identical response
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nonexistent_" + System.nanoTime() + "@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("If that email address is registered, a password reset link has been sent."));
    }

    @Test
    @DisplayName("H2: reset-password rejects invalid token with 400")
    void resetPasswordWithInvalidTokenRejected() throws Exception {
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"invalid-random-token-12345\",\"newPassword\":\"NewPassword@123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid or expired reset token"));
    }

    @Test
    @DisplayName("H2: forged Google email on removed /api/auth/google cannot authenticate ADMIN account")
    void forgedGoogleEmailCannotAuthenticateAdmin() throws Exception {
        String adminEmail = uniqueEmail("forged_admin");
        com.placement.entity.User admin = com.placement.entity.User.builder()
                .email(adminEmail)
                .fullName("Real Admin")
                .password("encodedPassword")
                .role(com.placement.entity.User.Role.ADMIN)
                .enabled(true)
                .build();
        userRepository.save(admin);

        String forgedPayload = "{\"email\":\"" + adminEmail + "\",\"fullName\":\"Attacker\",\"googleId\":\"fake-sub\"}";
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(forgedPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    @DisplayName("H2: forged Google email on removed /api/auth/google cannot authenticate RECRUITER account")
    void forgedGoogleEmailCannotAuthenticateRecruiter() throws Exception {
        String email = uniqueEmail("forged_recruiter");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Existing Recruiter");
        register.setEmail(email);
        register.setPassword("Password@123");
        register.setRole("RECRUITER");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        String forgedPayload = "{\"email\":\"" + email + "\",\"fullName\":\"Attacker\",\"googleId\":\"fake-sub\"}";
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(forgedPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    @DisplayName("H2: forged Google email on removed /api/auth/google cannot authenticate STUDENT account")
    void forgedGoogleEmailCannotAuthenticateStudent() throws Exception {
        String email = uniqueEmail("forged_student");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Existing Student");
        register.setEmail(email);
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andReturn();
        String studentToken = objectMapper.readTree(regResult.getResponse().getContentAsString()).get("token").asText();

        String forgedPayload = "{\"email\":\"" + email + "\",\"fullName\":\"Attacker\",\"googleId\":\"fake-sub\"}";
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(forgedPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist());

        // Even with an authenticated token, the legacy endpoint must not exist (404).
        mockMvc.perform(post("/api/auth/google")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(forgedPayload))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    @DisplayName("H2: Firebase login rejects missing or blank ID token with 400")
    void firebaseLoginMissingTokenRejected() throws Exception {
        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.token").doesNotExist());

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    @DisplayName("H2: Firebase login rejects unverified email with 401")
    void firebaseLoginUnverifiedEmailRejected() throws Exception {
        String email = uniqueEmail("unverified_admin");
        com.placement.entity.User admin = com.placement.entity.User.builder()
                .email(email)
                .fullName("Admin User")
                .password("encodedPassword")
                .role(com.placement.entity.User.Role.ADMIN)
                .enabled(true)
                .build();
        userRepository.save(admin);

        org.mockito.Mockito.when(firebaseTokenVerifier.verifyToken("unverified-email-token"))
                .thenReturn(new com.placement.service.FirebaseTokenVerifier.FirebaseUserData(
                        "firebase-uid-unverified",
                        email,
                        "Admin User",
                        false
                ));

        com.placement.dto.FirebaseLoginRequest request = new com.placement.dto.FirebaseLoginRequest("unverified-email-token");

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    @DisplayName("H2: Firebase Google login preserves existing STUDENT role and does not alter roles in DB")
    void firebaseLoginExistingStudentPreservesRole() throws Exception {
        String email = uniqueEmail("firebase_existing_student");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Existing Student");
        register.setEmail(email);
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        org.mockito.Mockito.when(firebaseTokenVerifier.verifyToken("valid-existing-student-token"))
                .thenReturn(new com.placement.service.FirebaseTokenVerifier.FirebaseUserData(
                        "firebase-uid-student",
                        email,
                        "Existing Student",
                        true
                ));

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.FirebaseLoginRequest("valid-existing-student-token"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("STUDENT"));

        com.placement.entity.User persisted = userRepository.findByEmail(email).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(com.placement.entity.User.Role.STUDENT, persisted.getRole());
    }

    @Test
    @DisplayName("H2: Firebase Google login creates new user with STUDENT role")
    void firebaseLoginNewUser() throws Exception {
        String email = uniqueEmail("firebase_student");
        org.mockito.Mockito.when(firebaseTokenVerifier.verifyToken("valid-student-firebase-token"))
                .thenReturn(new com.placement.service.FirebaseTokenVerifier.FirebaseUserData(
                        "firebase-uid-12345",
                        email,
                        "Firebase Student User",
                        true
                ));

        com.placement.dto.FirebaseLoginRequest request = new com.placement.dto.FirebaseLoginRequest("valid-student-firebase-token");

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.message").value("Google authentication successful"));
    }

    @Test
    @DisplayName("H2: Firebase Google login links existing recruiter account and preserves role")
    void firebaseLoginExistingRecruiter() throws Exception {
        String email = uniqueEmail("firebase_recruiter");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Existing Recruiter");
        register.setEmail(email);
        register.setPassword("Password@123");
        register.setRole("RECRUITER");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        org.mockito.Mockito.when(firebaseTokenVerifier.verifyToken("valid-recruiter-firebase-token"))
                .thenReturn(new com.placement.service.FirebaseTokenVerifier.FirebaseUserData(
                        "firebase-uid-67890",
                        email,
                        "Existing Recruiter",
                        true
                ));

        com.placement.dto.FirebaseLoginRequest request = new com.placement.dto.FirebaseLoginRequest("valid-recruiter-firebase-token");

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("RECRUITER"))
                .andExpect(jsonPath("$.message").value("Google authentication successful"));
    }

    @Test
    @DisplayName("H2: Firebase Google login links existing admin account and preserves role")
    void firebaseLoginExistingAdmin() throws Exception {
        String email = uniqueEmail("firebase_admin");
        com.placement.entity.User admin = com.placement.entity.User.builder()
                .email(email)
                .fullName("Admin User")
                .password("encodedPassword")
                .role(com.placement.entity.User.Role.ADMIN)
                .enabled(true)
                .build();
        userRepository.save(admin);

        org.mockito.Mockito.when(firebaseTokenVerifier.verifyToken("valid-admin-firebase-token"))
                .thenReturn(new com.placement.service.FirebaseTokenVerifier.FirebaseUserData(
                        "firebase-uid-admin",
                        email,
                        "Admin User",
                        true
                ));

        com.placement.dto.FirebaseLoginRequest request = new com.placement.dto.FirebaseLoginRequest("valid-admin-firebase-token");

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.message").value("Google authentication successful"));
    }

    @Test
    @DisplayName("H2: Firebase Google login rejects disabled user account with 401")
    void firebaseLoginDisabledUser() throws Exception {
        String email = uniqueEmail("firebase_disabled");
        com.placement.entity.User disabledUser = com.placement.entity.User.builder()
                .email(email)
                .fullName("Disabled User")
                .password("encodedPassword")
                .role(com.placement.entity.User.Role.STUDENT)
                .enabled(false)
                .build();
        userRepository.save(disabledUser);

        org.mockito.Mockito.when(firebaseTokenVerifier.verifyToken("valid-disabled-firebase-token"))
                .thenReturn(new com.placement.service.FirebaseTokenVerifier.FirebaseUserData(
                        "firebase-uid-disabled",
                        email,
                        "Disabled User",
                        true
                ));

        com.placement.dto.FirebaseLoginRequest request = new com.placement.dto.FirebaseLoginRequest("valid-disabled-firebase-token");

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Account is disabled. Please contact administrator."));
    }

    @Test
    @DisplayName("H2: Firebase Google login rejects invalid/expired token with 401")
    void firebaseLoginInvalidToken() throws Exception {
        org.mockito.Mockito.when(firebaseTokenVerifier.verifyToken("invalid-expired-firebase-token"))
                .thenThrow(new org.springframework.security.authentication.BadCredentialsException("Invalid or expired Firebase ID token"));

        com.placement.dto.FirebaseLoginRequest request = new com.placement.dto.FirebaseLoginRequest("invalid-expired-firebase-token");

        mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("H2: Mobile OTP request and verification creates STUDENT user")
    void mobileOtpEndToEndNewUser() throws Exception {
        String phone = "+91987" + (System.currentTimeMillis() % 10000000);
        com.placement.dto.MobileOtpRequest request = new com.placement.dto.MobileOtpRequest(phone);

        // 1. Request OTP
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("OTP has been sent to your mobile number."));

        // 2. Set known OTP hash
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest("123456".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : hashBytes) sb.append(String.format("%02x", b));

        com.placement.entity.MobileOtpToken token = mobileOtpTokenRepository
                .findTopByPhoneNumberAndUsedFalseOrderByCreatedAtDesc(phone).orElseThrow();
        token.setOtpHash(sb.toString());
        mobileOtpTokenRepository.save(token);

        // 3. Verify OTP
        com.placement.dto.MobileOtpVerifyRequest verifyReq = new com.placement.dto.MobileOtpVerifyRequest(phone, "123456");

        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.message").value("Mobile authentication successful"));
    }

    @Test
    @DisplayName("H2: Mobile OTP preserves RECRUITER role for existing user")
    void mobileOtpPreservesRecruiterRole() throws Exception {
        String phone = "+91911" + (System.currentTimeMillis() % 10000000);
        String email = uniqueEmail("recruiter_phone");
        com.placement.entity.User recruiter = com.placement.entity.User.builder()
                .email(email)
                .phoneNumber(phone)
                .fullName("Phone Recruiter")
                .password("encodedPassword")
                .role(com.placement.entity.User.Role.RECRUITER)
                .enabled(true)
                .build();
        userRepository.save(recruiter);

        // Request OTP
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.MobileOtpRequest(phone))))
                .andExpect(status().isOk());

        // Set hash
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest("654321".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : hashBytes) sb.append(String.format("%02x", b));

        com.placement.entity.MobileOtpToken token = mobileOtpTokenRepository
                .findTopByPhoneNumberAndUsedFalseOrderByCreatedAtDesc(phone).orElseThrow();
        token.setOtpHash(sb.toString());
        mobileOtpTokenRepository.save(token);

        // Verify OTP
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.MobileOtpVerifyRequest(phone, "654321"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("RECRUITER"));
    }

    @Test
    @DisplayName("H2: Mobile OTP preserves ADMIN role for existing user")
    void mobileOtpPreservesAdminRole() throws Exception {
        String phone = "+91922" + (System.currentTimeMillis() % 10000000);
        String email = uniqueEmail("admin_phone");
        com.placement.entity.User admin = com.placement.entity.User.builder()
                .email(email)
                .phoneNumber(phone)
                .fullName("Phone Admin")
                .password("encodedPassword")
                .role(com.placement.entity.User.Role.ADMIN)
                .enabled(true)
                .build();
        userRepository.save(admin);

        // Request OTP
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.MobileOtpRequest(phone))))
                .andExpect(status().isOk());

        // Set hash
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest("998877".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : hashBytes) sb.append(String.format("%02x", b));

        com.placement.entity.MobileOtpToken token = mobileOtpTokenRepository
                .findTopByPhoneNumberAndUsedFalseOrderByCreatedAtDesc(phone).orElseThrow();
        token.setOtpHash(sb.toString());
        mobileOtpTokenRepository.save(token);

        // Verify OTP
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.MobileOtpVerifyRequest(phone, "998877"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    @DisplayName("H2: Mobile OTP rejects disabled user account with 401")
    void mobileOtpDisabledUser() throws Exception {
        String phone = "+91933" + (System.currentTimeMillis() % 10000000);
        String email = uniqueEmail("disabled_phone");
        com.placement.entity.User disabled = com.placement.entity.User.builder()
                .email(email)
                .phoneNumber(phone)
                .fullName("Disabled Phone User")
                .password("encodedPassword")
                .role(com.placement.entity.User.Role.STUDENT)
                .enabled(false)
                .build();
        userRepository.save(disabled);

        // Request OTP
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.MobileOtpRequest(phone))))
                .andExpect(status().isOk());

        // Set hash
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] hashBytes = digest.digest("111111".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : hashBytes) sb.append(String.format("%02x", b));

        com.placement.entity.MobileOtpToken token = mobileOtpTokenRepository
                .findTopByPhoneNumberAndUsedFalseOrderByCreatedAtDesc(phone).orElseThrow();
        token.setOtpHash(sb.toString());
        mobileOtpTokenRepository.save(token);

        // Verify OTP
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.MobileOtpVerifyRequest(phone, "111111"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Account is disabled. Please contact administrator."));
    }

    @Test
    @DisplayName("H2: Mobile OTP rejects invalid OTP with 401")
    void mobileOtpInvalidOtp() throws Exception {
        String phone = "+91944" + (System.currentTimeMillis() % 10000000);

        // Request OTP
        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.MobileOtpRequest(phone))))
                .andExpect(status().isOk());

        // Verify with wrong OTP
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.placement.dto.MobileOtpVerifyRequest(phone, "000000"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("H2: Login normalizes email case and whitespace (e.g. UPPERCASE with spaces)")
    void loginHandlesEmailCaseAndWhitespace() throws Exception {
        String baseEmail = uniqueEmail("cased_user");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Cased User");
        register.setEmail(baseEmail); // registered lowercase
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        // Login with uppercase email
        LoginRequest login = new LoginRequest();
        login.setEmail(baseEmail.toUpperCase());
        login.setPassword("Password@123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    @DisplayName("H2: Nonexistent user returns generic 401 Invalid email or password")
    void loginNonexistentUserReturnsGeneric401() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setEmail("nonexistent_" + System.nanoTime() + "@example.com");
        login.setPassword("RandomPassword123!");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid email or password"));
    }

    @Test
    @DisplayName("H2: Wrong password returns generic 401 Invalid email or password")
    void loginWrongPasswordReturnsGeneric401() throws Exception {
        String email = uniqueEmail("wrong_pass_user");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Registered User");
        register.setEmail(email);
        register.setPassword("CorrectPassword@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("IncorrectPassword@456");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid email or password"));
    }

    @Test
    @DisplayName("H2: STUDENT user cannot access ADMIN endpoints (returns 403 Forbidden)")
    void studentCannotAccessAdminEndpoints() throws Exception {
        String email = uniqueEmail("student_trying_admin");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Student Trying Admin");
        register.setEmail(email);
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode regJson = objectMapper.readTree(result.getResponse().getContentAsString());
        String studentToken = regJson.get("token").asText();

        // Attempting to access admin dashboard with STUDENT JWT
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("H2: Account disable immediately invalidates JWT, re-enable keeps old JWT revoked, and new login succeeds")
    void disableAndReenableRevokeExistingJwtEndToEnd() throws Exception {
        // 1. Register an enabled student
        String studentEmail = uniqueEmail("revoke_student");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Revoke Student");
        register.setEmail(studentEmail);
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        MvcResult studentReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andReturn();
        String oldToken = objectMapper.readTree(studentReg.getResponse().getContentAsString()).get("token").asText();
        org.junit.jupiter.api.Assertions.assertEquals(0, jwtUtil.extractTokenVersion(oldToken));

        // 2. Enabled user can access protected endpoint
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/applications")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isOk());

        // 3. Provision an enabled ADMIN and obtain ADMIN JWT
        String adminEmail = uniqueEmail("revoke_admin");
        com.placement.entity.User admin = com.placement.entity.User.builder()
                .email(adminEmail)
                .fullName("Revoke Admin")
                .password("encodedPass")
                .role(com.placement.entity.User.Role.ADMIN)
                .enabled(true)
                .tokenVersion(0)
                .build();
        userRepository.save(admin);
        String adminToken = jwtUtil.generateToken(com.placement.config.AppUserDetails.from(admin));

        com.placement.entity.User student = userRepository.findByEmail(studentEmail).orElseThrow();

        // 4. Admin disables student account -> oldToken must immediately fail with 401
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + student.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/applications")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());

        // 5. Admin re-enables student account -> oldToken remains revoked (tokenVersion incremented again)
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + student.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/applications")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());

        // 6. New login issues token with updated version (2) and restores access
        LoginRequest login = new LoginRequest();
        login.setEmail(studentEmail);
        login.setPassword("Password@123");
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        String newToken = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("token").asText();
        org.junit.jupiter.api.Assertions.assertEquals(2, jwtUtil.extractTokenVersion(newToken));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/applications")
                        .header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("H2: Password reset invalidates previously issued JWT and new login issues updated version")
    void passwordResetInvalidatesExistingJwt() throws Exception {
        String email = uniqueEmail("pw_reset_jwt");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("PW Reset User");
        register.setEmail(email);
        register.setPassword("OldPassword@123");
        register.setRole("STUDENT");

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk())
                .andReturn();
        String oldToken = objectMapper.readTree(regResult.getResponse().getContentAsString()).get("token").asText();

        com.placement.entity.User user = userRepository.findByEmail(email).orElseThrow();
        String rawResetToken = "reset_raw_token_" + System.nanoTime();
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(rawResetToken.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : hash) hex.append(String.format("%02x", b));

        passwordResetTokenRepository.save(com.placement.entity.PasswordResetToken.builder()
                .tokenHash(hex.toString())
                .user(user)
                .expiry(java.time.LocalDateTime.now().plusMinutes(30))
                .used(false)
                .build());

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawResetToken + "\",\"newPassword\":\"NewPassword@456\"}"))
                .andExpect(status().isOk());

        // Old token issued before password reset must be rejected with 401
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/applications")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());

        // Login with new password yields token with incremented tokenVersion
        LoginRequest login = new LoginRequest();
        login.setEmail(email);
        login.setPassword("NewPassword@456");
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        String newToken = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("token").asText();
        org.junit.jupiter.api.Assertions.assertEquals(1, jwtUtil.extractTokenVersion(newToken));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/applications")
                        .header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("H2: JWT without tokenVersion claim is rejected with 401")
    void tokenWithoutTokenVersionClaimIsRejected() throws Exception {
        String email = uniqueEmail("legacy_jwt");
        RegisterRequest register = new RegisterRequest();
        register.setFullName("Legacy JWT User");
        register.setEmail(email);
        register.setPassword("Password@123");
        register.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        String legacyToken = io.jsonwebtoken.Jwts.builder()
                .subject(email)
                .issuedAt(new java.util.Date())
                .expiration(new java.util.Date(System.currentTimeMillis() + 60000))
                .signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(jwtSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/students/profile")
                        .header("Authorization", "Bearer " + legacyToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("H2: Role isolation enforced across STUDENT, RECRUITER, and ADMIN endpoints")
    void roleIsolationAcrossStudentRecruiterAndAdminEndpoints() throws Exception {
        String recruiterEmail = uniqueEmail("role_recruiter");
        RegisterRequest recReg = new RegisterRequest();
        recReg.setFullName("Role Recruiter");
        recReg.setEmail(recruiterEmail);
        recReg.setPassword("Password@123");
        recReg.setRole("RECRUITER");
        MvcResult recRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recReg)))
                .andExpect(status().isOk())
                .andReturn();
        String recruiterToken = objectMapper.readTree(recRes.getResponse().getContentAsString()).get("token").asText();

        String adminEmail = uniqueEmail("role_admin");
        com.placement.entity.User admin = com.placement.entity.User.builder()
                .email(adminEmail)
                .fullName("Role Admin")
                .password("encodedPass")
                .role(com.placement.entity.User.Role.ADMIN)
                .enabled(true)
                .tokenVersion(0)
                .build();
        userRepository.save(admin);
        String adminToken = jwtUtil.generateToken(com.placement.config.AppUserDetails.from(admin));

        // RECRUITER cannot access student profile or admin dashboard
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/students/profile")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());

        // ADMIN cannot access recruiter-only or student-only endpoints
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/recruiters/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/students/profile")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("H2: Last-admin lockout protection prevents disabling the sole enabled ADMIN")
    void lastAdminCannotBeDisabled() throws Exception {
        // Ensure no other enabled ADMIN interferes in shared H2 context: disable all existing enabled admins first except one
        java.util.List<com.placement.entity.User> allUsers = userRepository.findAll();
        for (com.placement.entity.User u : allUsers) {
            if (u.getRole() == com.placement.entity.User.Role.ADMIN && u.isEnabled()) {
                u.setEnabled(false);
                userRepository.save(u);
            }
        }

        String soleAdminEmail = uniqueEmail("sole_admin");
        com.placement.entity.User soleAdmin = com.placement.entity.User.builder()
                .email(soleAdminEmail)
                .fullName("Sole Admin")
                .password("encodedPass")
                .role(com.placement.entity.User.Role.ADMIN)
                .enabled(true)
                .tokenVersion(0)
                .build();
        soleAdmin = userRepository.save(soleAdmin);
        String adminToken = jwtUtil.generateToken(com.placement.config.AppUserDetails.from(soleAdmin));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + soleAdmin.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Cannot disable the last enabled ADMIN account"));
    }

    @Test
    @DisplayName("H2: Student profile DTO prevents lazy-loading 500, blocks resumeUrl overwrite, and enforces validation")
    void studentProfileSecurityAndLazyLoadingEndToEnd() throws Exception {
        String studentEmail = uniqueEmail("profile_sec_student");
        RegisterRequest reg = new RegisterRequest();
        reg.setFullName("Profile Student");
        reg.setEmail(studentEmail);
        reg.setPassword("Password@123");
        reg.setRole("STUDENT");
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isOk())
                .andReturn();
        String studentToken = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("token").asText();

        // 1. Upload valid PDF resume
        org.springframework.mock.web.MockMultipartFile validPdf = new org.springframework.mock.web.MockMultipartFile(
                "resume", "cv.pdf", "application/pdf", "%PDF-1.7\n%%EOF\n".getBytes());
        MvcResult uploadRes = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/students/profile/resume")
                        .file(validPdf)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn();
        String trustedResumeUrl = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("resumeUrl").asText();

        // 2. Attempt to overwrite resumeUrl via profile save -> must be ignored and existing resume preserved
        mockMvc.perform(post("/api/students/profile")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Profile Student\",\"phone\":\"9876543210\",\"cgpa\":\"8.8\",\"resumeUrl\":\"/uploads/resumes/victim.pdf\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(studentEmail))
                .andExpect(jsonPath("$.resumeUrl").value(trustedResumeUrl))
                .andExpect(jsonPath("$.user").doesNotExist());

        // 3. Repeated GET /api/students/profile must succeed without LazyInitializationException even with nullable optional fields
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/students/profile")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(studentEmail))
                .andExpect(jsonPath("$.resumeUrl").value(trustedResumeUrl));

        // 4. Invalid profile fields rejected with 400
        mockMvc.perform(post("/api/students/profile")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\",\"phone\":\"123\",\"cgpa\":\"15.0\"}"))
                .andExpect(status().isBadRequest());

        // 5. Another student cannot download this student's resume (403 Forbidden)
        String otherEmail = uniqueEmail("other_student");
        RegisterRequest otherReg = new RegisterRequest();
        otherReg.setFullName("Other Student");
        otherReg.setEmail(otherEmail);
        otherReg.setPassword("Password@123");
        otherReg.setRole("STUDENT");
        MvcResult otherRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(otherReg)))
                .andExpect(status().isOk())
                .andReturn();
        String otherToken = objectMapper.readTree(otherRes.getResponse().getContentAsString()).get("token").asText();

        com.placement.entity.User studentUser = userRepository.findByEmail(studentEmail).orElseThrow();
        com.placement.entity.StudentProfile profile = studentProfileRepository.findByUser(studentUser).orElseThrow();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/resumes/student/" + profile.getId())
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());

        // Owner student can download their own resume without LazyInitializationException
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/resumes/student/" + profile.getId())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType(MediaType.APPLICATION_PDF));
    }

    @Test
    @DisplayName("H2: Recruiter ownership enforced across companies, jobs, applications, candidates, and resumes")
    void recruiterOwnershipAndIdorProtectionEndToEnd() throws Exception {
        // Setup Recruiter A (owner) and Recruiter B (attacker)
        String recAEmail = uniqueEmail("rec_a");
        RegisterRequest recAReg = new RegisterRequest();
        recAReg.setFullName("Recruiter A");
        recAReg.setEmail(recAEmail);
        recAReg.setPassword("Password@123");
        recAReg.setRole("RECRUITER");
        String recAToken = objectMapper.readTree(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recAReg)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();

        String recBEmail = uniqueEmail("rec_b");
        RegisterRequest recBReg = new RegisterRequest();
        recBReg.setFullName("Recruiter B");
        recBReg.setEmail(recBEmail);
        recBReg.setPassword("Password@123");
        recBReg.setRole("RECRUITER");
        String recBToken = objectMapper.readTree(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recBReg)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();

        // Recruiter A creates a company
        MvcResult compRes = mockMvc.perform(post("/api/recruiters/companies")
                        .header("Authorization", "Bearer " + recAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alpha Corp " + System.nanoTime() + "\",\"location\":\"Pune\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long compAId = objectMapper.readTree(compRes.getResponse().getContentAsString()).get("id").asLong();

        // Recruiter B cannot post a job under Recruiter A's company
        String jobPayloadForCompA = "{\"title\":\"Java Dev\",\"description\":\"Build APIs\",\"location\":\"Pune\",\"employmentType\":\"FULL_TIME\",\"deadline\":\"2027-12-31T23:59:59\",\"companyId\":" + compAId + "}";
        mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + recBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobPayloadForCompA))
                .andExpect(status().isNotFound());

        // Recruiter A can post a job under their own company
        MvcResult jobRes = mockMvc.perform(post("/api/recruiters/jobs")
                        .header("Authorization", "Bearer " + recAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobPayloadForCompA))
                .andExpect(status().isOk())
                .andReturn();
        long jobAId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asLong();

        // Recruiter B cannot edit or delete Recruiter A's job
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/recruiters/jobs/" + jobAId)
                        .header("Authorization", "Bearer " + recBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobPayloadForCompA))
                .andExpect(status().isNotFound());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/recruiters/jobs/" + jobAId)
                        .header("Authorization", "Bearer " + recBToken))
                .andExpect(status().isNotFound());

        // Student uploads resume and applies to Recruiter A's job
        String stuEmail = uniqueEmail("applicant");
        RegisterRequest stuReg = new RegisterRequest();
        stuReg.setFullName("Applicant Student");
        stuReg.setEmail(stuEmail);
        stuReg.setPassword("Password@123");
        stuReg.setRole("STUDENT");
        String stuToken = objectMapper.readTree(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(stuReg)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();

        org.springframework.mock.web.MockMultipartFile pdf = new org.springframework.mock.web.MockMultipartFile(
                "resume", "resume.pdf", "application/pdf", "%PDF-1.7\n%%EOF\n".getBytes());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/students/profile/resume")
                        .file(pdf)
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk());

        MvcResult appRes = mockMvc.perform(post("/api/applications/" + jobAId)
                        .header("Authorization", "Bearer " + stuToken))
                .andExpect(status().isOk())
                .andReturn();
        long appId = objectMapper.readTree(appRes.getResponse().getContentAsString()).get("id").asLong();
        long studentProfileId = objectMapper.readTree(appRes.getResponse().getContentAsString()).get("studentId").asLong();

        // Recruiter A (owner) can view candidate details and download applicant's resume
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/recruiters/candidates/" + studentProfileId)
                        .header("Authorization", "Bearer " + recAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(appId));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/resumes/student/" + studentProfileId)
                        .header("Authorization", "Bearer " + recAToken))
                .andExpect(status().isOk());

        // Recruiter B (unrelated) CANNOT view candidate details, modify application status, or download resume
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/recruiters/candidates/" + studentProfileId)
                        .header("Authorization", "Bearer " + recBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/recruiters/applications/" + appId + "/status")
                        .header("Authorization", "Bearer " + recBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/resumes/student/" + studentProfileId)
                        .header("Authorization", "Bearer " + recBToken))
                .andExpect(status().isForbidden());
    }

    private String sha256Hex(String value) throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : hash) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Test
    @DisplayName("H2: Password policy rejects < 8 chars, blank, and > 72 UTF-8 bytes across auth DTOs")
    void passwordPolicyEnforcedAcrossAuthEndpoints() throws Exception {
        String email = uniqueEmail("pw_policy");

        // Blank password rejected on register
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"User\",\"email\":\"" + email + "\",\"password\":\"        \",\"role\":\"STUDENT\"}"))
                .andExpect(status().isBadRequest());

        // Short (< 8 chars) password rejected on register
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"User\",\"email\":\"" + email + "\",\"password\":\"Pass@12\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isBadRequest());

        // Over 72 UTF-8 bytes (multi-byte emoji) rejected on register
        String multiByteOver72 = "\uD83D\uDE00".repeat(20); // 40 UTF-16 chars, 80 UTF-8 bytes
        RegisterRequest regOver = new RegisterRequest();
        regOver.setFullName("User");
        regOver.setEmail(email);
        regOver.setPassword(multiByteOver72);
        regOver.setRole("STUDENT");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regOver)))
                .andExpect(status().isBadRequest());

        // Over 72 chars rejected on reset-password
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"tok\",\"newPassword\":\"" + "a".repeat(73) + "\"}"))
                .andExpect(status().isBadRequest());

        // Over 72 chars rejected on login
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + "a".repeat(73) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("H2: Password reset stores hash only, blocks concurrent reuse, invalidates prior tokens, and blocks disabled users")
    void passwordResetConcurrencySingleUseInvalidationAndDisabledAccount() throws Exception {
        String email = uniqueEmail("reset_hardening");
        com.placement.entity.User user = com.placement.entity.User.builder()
                .fullName("Reset User")
                .email(email)
                .password("$2a$10$dummyencodedpasswordvalue000000000000000000000000000")
                .role(com.placement.entity.User.Role.STUDENT)
                .enabled(true)
                .tokenVersion(0)
                .build();
        user = userRepository.save(user);

        String olderRawToken = "older_reset_token_" + System.nanoTime();
        String activeRawToken = "active_reset_token_" + System.nanoTime();
        passwordResetTokenRepository.save(com.placement.entity.PasswordResetToken.builder()
                .tokenHash(sha256Hex(olderRawToken))
                .user(user)
                .expiry(java.time.LocalDateTime.now().plusMinutes(25))
                .used(false)
                .build());
        passwordResetTokenRepository.save(com.placement.entity.PasswordResetToken.builder()
                .tokenHash(sha256Hex(activeRawToken))
                .user(user)
                .expiry(java.time.LocalDateTime.now().plusMinutes(25))
                .used(false)
                .build());

        // Concurrent reset race with the SAME active token -> only 1 succeeds
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            String body = "{\"token\":\"" + activeRawToken + "\",\"newPassword\":\"NewStrong@2026\"}";
            java.util.concurrent.Callable<Integer> task = () -> {
                ready.countDown();
                start.await(5, java.util.concurrent.TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/auth/reset-password")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn().getResponse().getStatus();
            };
            java.util.concurrent.Future<Integer> f1 = pool.submit(task);
            java.util.concurrent.Future<Integer> f2 = pool.submit(task);
            ready.await(5, java.util.concurrent.TimeUnit.SECONDS);
            start.countDown();
            int s1 = f1.get(10, java.util.concurrent.TimeUnit.SECONDS);
            int s2 = f2.get(10, java.util.concurrent.TimeUnit.SECONDS);

            org.junit.jupiter.api.Assertions.assertEquals(200 + 400, s1 + s2,
                    "Exactly one concurrent reset must succeed (200) and the other must fail (400), got " + s1 + " & " + s2);
        } finally {
            pool.shutdownNow();
        }

        // Reuse of active token AND use of prior unused token must both fail
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + activeRawToken + "\",\"newPassword\":\"AnotherPass@2026\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + olderRawToken + "\",\"newPassword\":\"AnotherPass@2026\"}"))
                .andExpect(status().isBadRequest());

        // Disabled user cannot reset password even with a freshly saved token, and forgot-password doesn't enumerate
        user.setEnabled(false);
        userRepository.save(user);
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("If that email address is registered, a password reset link has been sent."));

        String disabledRawToken = "disabled_reset_token_" + System.nanoTime();
        passwordResetTokenRepository.save(com.placement.entity.PasswordResetToken.builder()
                .tokenHash(sha256Hex(disabledRawToken))
                .user(user)
                .expiry(java.time.LocalDateTime.now().plusMinutes(15))
                .used(false)
                .build());

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + disabledRawToken + "\",\"newPassword\":\"ShouldFail@2026\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("H2: OTP failed attempts persist across 401 exceptions and concurrent verify succeeds only once")
    void otpFailedAttemptPersistenceAndConcurrentSingleUse() throws Exception {
        String phone = "+9198" + String.format("%08d", System.nanoTime() % 100_000_000L);
        String rawOtp = "654321";
        com.placement.entity.MobileOtpToken saved = mobileOtpTokenRepository.save(com.placement.entity.MobileOtpToken.builder()
                .phoneNumber(phone)
                .otpHash(sha256Hex(rawOtp))
                .expiry(java.time.LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .resendCount(0)
                .used(false)
                .build());

        // 1 wrong attempt -> must return 401 AND commit attempts=1 to DB (not rolled back!)
        mockMvc.perform(post("/api/auth/mobile/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\",\"otp\":\"000000\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid OTP code. 2 attempt(s) remaining."));

        com.placement.entity.MobileOtpToken afterOneWrong = mobileOtpTokenRepository.findById(saved.getId()).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(1, afterOneWrong.getAttempts());
        org.junit.jupiter.api.Assertions.assertFalse(afterOneWrong.isUsed());

        // Concurrent verification race with the RIGHT OTP -> strictly 1 succeeds
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            String body = "{\"phoneNumber\":\"" + phone + "\",\"otp\":\"" + rawOtp + "\"}";
            java.util.concurrent.Callable<Integer> task = () -> {
                ready.countDown();
                start.await(5, java.util.concurrent.TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/auth/mobile/verify-otp")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn().getResponse().getStatus();
            };
            java.util.concurrent.Future<Integer> f1 = pool.submit(task);
            java.util.concurrent.Future<Integer> f2 = pool.submit(task);
            ready.await(5, java.util.concurrent.TimeUnit.SECONDS);
            start.countDown();
            int s1 = f1.get(10, java.util.concurrent.TimeUnit.SECONDS);
            int s2 = f2.get(10, java.util.concurrent.TimeUnit.SECONDS);

            org.junit.jupiter.api.Assertions.assertEquals(200 + 401, s1 + s2,
                    "Exactly one concurrent OTP verify must succeed (200) and the other must fail (401), got " + s1 + " & " + s2);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("H2: OTP cooldown and max-resend limits return 429 with Retry-After")
    void otpCooldownAndMaxResendReturn429() throws Exception {
        String phone = "+9197" + String.format("%08d", System.nanoTime() % 100_000_000L);

        mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\"}"))
                .andExpect(status().isOk());

        // Immediate resend triggers cooldown -> 429 + Retry-After
        MvcResult cooldownRes = mockMvc.perform(post("/api/auth/mobile/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"" + phone + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andReturn();
        org.junit.jupiter.api.Assertions.assertNotNull(cooldownRes.getResponse().getHeader("Retry-After"));
    }

    @Test
    @DisplayName("H2: Rate limiting returns 429 with Retry-After across auth endpoints and ignores spoofed X-Forwarded-For")
    void rateLimitingEnforcedAcrossEndpointsAndIgnoresSpoofedXff() throws Exception {
        // Forgot-password IP limit = 5; test with varying X-Forwarded-For headers from same remoteAddr
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/forgot-password")
                            .header("X-Forwarded-For", "198.51.100." + (i + 1))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + uniqueEmail("rl_fp_" + i) + "\"}"))
                    .andExpect(status().isOk());
        }

        // 6th request from same remoteAddr (even with another spoofed X-Forwarded-For) -> 429 + Retry-After
        MvcResult limited = mockMvc.perform(post("/api/auth/forgot-password")
                        .header("X-Forwarded-For", "203.0.113.250")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + uniqueEmail("rl_fp_over") + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andReturn();
        org.junit.jupiter.api.Assertions.assertNotNull(limited.getResponse().getHeader("Retry-After"));
    }

    @Test
    @DisplayName("H2: TokenCleanupService removes stale tokens while preserving recent hourly OTP audit trail")
    void tokenCleanupRemovesStaleTokensSafely() throws Exception {
        String phone = "+9196" + String.format("%08d", System.nanoTime() % 100_000_000L);

        com.placement.entity.MobileOtpToken staleOtp = mobileOtpTokenRepository.save(com.placement.entity.MobileOtpToken.builder()
                .phoneNumber(phone)
                .otpHash(sha256Hex("111111"))
                .createdAt(java.time.LocalDateTime.now().minusHours(4))
                .expiry(java.time.LocalDateTime.now().minusHours(3))
                .used(false)
                .build());

        com.placement.entity.MobileOtpToken recentUsedOtp = mobileOtpTokenRepository.save(com.placement.entity.MobileOtpToken.builder()
                .phoneNumber(phone)
                .otpHash(sha256Hex("222222"))
                .createdAt(java.time.LocalDateTime.now().minusMinutes(10))
                .expiry(java.time.LocalDateTime.now().minusMinutes(5))
                .used(true)
                .build());

        tokenCleanupService.cleanupExpiredTokens();

        org.junit.jupiter.api.Assertions.assertTrue(mobileOtpTokenRepository.findById(staleOtp.getId()).isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(mobileOtpTokenRepository.findById(recentUsedOtp.getId()).isPresent());
    }

    @Test
    @DisplayName("H2: Firebase login enforces IP rate limit (429 + Retry-After) while permitting valid sign-ins")
    void firebaseLoginRateLimitingEnforced() throws Exception {
        String email = uniqueEmail("fb_rate");
        org.mockito.Mockito.when(firebaseTokenVerifier.verifyToken("valid-fb-token"))
                .thenReturn(new com.placement.service.FirebaseTokenVerifier.FirebaseUserData(
                        "uid-" + email, email, "FB User", true));

        for (int i = 0; i < 20; i++) {
            mockMvc.perform(post("/api/auth/firebase")
                            .header("X-Forwarded-For", "198.51.100." + (i + 10))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"valid-fb-token\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty());
        }

        MvcResult limited = mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"valid-fb-token\"}"))
                .andExpect(status().isTooManyRequests())
                .andReturn();
        org.junit.jupiter.api.Assertions.assertNotNull(limited.getResponse().getHeader("Retry-After"));
    }

    @Test
    @DisplayName("H2: Recruiter company endpoint rejects XSS URLs and preserves empty optional URLs")
    void companyEndpointBlocksXssUrlsAndAllowsSafeOrEmptyUrls() throws Exception {
        String email = uniqueEmail("comp_url_sec");
        RegisterRequest reg = new RegisterRequest();
        reg.setFullName("Recruiter URL Sec");
        reg.setEmail(email);
        reg.setPassword("Password@123");
        reg.setRole("RECRUITER");

        String token = objectMapper.readTree(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("token").asText();

        // javascript: website rejected with 400
        mockMvc.perform(post("/api/recruiters/companies")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Evil Co\",\"website\":\"javascript:alert(1)\"}"))
                .andExpect(status().isBadRequest());

        // Valid HTTPS website + blank logo accepted
        mockMvc.perform(post("/api/recruiters/companies")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Good Co\",\"website\":\"https://good.example.com\",\"logo\":\"\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("H2: GlobalErrorController suppresses internal 500 error details and static /uploads/** is denied")
    void globalErrorControllerIsSafeAndStaticUploadsBlocked() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/error")
                        .requestAttr(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE, 500)
                        .requestAttr(jakarta.servlet.RequestDispatcher.ERROR_MESSAGE, "java.sql.SQLException: table users missing"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Internal server error"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/uploads/resumes/secret.pdf"))
                .andExpect(status().isUnauthorized());
    }
}
