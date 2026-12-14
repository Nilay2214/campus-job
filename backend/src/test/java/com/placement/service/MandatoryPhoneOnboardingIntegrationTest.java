package com.placement.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.config.AppUserDetails;
import com.placement.config.JwtUtil;
import com.placement.dto.LoginRequest;
import com.placement.dto.FirebaseLoginRequest;
import com.placement.dto.MobileOtpRequest;
import com.placement.dto.RegisterRequest;
import com.placement.entity.Application;
import com.placement.entity.Company;
import com.placement.entity.Job;
import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.repository.ApplicationRepository;
import com.placement.repository.CompanyRepository;
import com.placement.repository.JobRepository;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import com.placement.service.FileStorageService;
import com.placement.service.FirebaseTokenVerifier.FirebaseUserData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.concurrent.atomic.AtomicLong;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MandatoryPhoneOnboardingIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(200_000_000L);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudentProfileRepository studentProfileRepository;

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthRateLimitService authRateLimitService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @MockBean
    private FirebaseTokenVerifier firebaseTokenVerifier;

    @MockBean
    private JavaMailSender mailSender;

    @MockBean
    private SmsService smsService;

    @MockBean
    private FileStorageService fileStorageService;

    @BeforeEach
    void resetLimiters() {
        authRateLimitService.resetAll();
        loginAttemptService.resetAll();
    }

    private String nextPhone() {
        return "+919" + String.format("%09d", SEQ.getAndIncrement() % 1_000_000_000L);
    }

    private String uniqueEmail(String prefix) {
        return prefix + SEQ.getAndIncrement() + "@example.com";
    }

    @Test
    void studentAndRecruiterRegistration_requireValidPhone_andStoreAsUnverifiedPendingPhoneOnly() throws Exception {
        // Phone onboarding occurs after email verification, so registration can omit the phone.
        RegisterRequest missingPhone = new RegisterRequest();
        missingPhone.setFullName("No Phone Student");
        String noPhoneEmail = uniqueEmail("no_phone");
        missingPhone.setEmail(noPhoneEmail);
        missingPhone.setPassword("StrongPass@123");
        missingPhone.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingPhone)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresEmailVerification").value(true));
        User noPhoneUser = userRepository.findByEmail(noPhoneEmail).orElseThrow();
        assertNull(noPhoneUser.getPendingPhoneNumber());
        assertFalse(noPhoneUser.isPhoneOnboardingRequired());

        // Disallowed US country code -> 400
        RegisterRequest usReq = new RegisterRequest();
        usReq.setFullName("US Student");
        usReq.setEmail(uniqueEmail("us_phone"));
        usReq.setPhoneNumber("+1 (415) 555-2671");
        usReq.setPassword("StrongPass@123");
        usReq.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(usReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Mobile OTP is not supported for this country code."));

        // Recruiter with formatted Indian number -> normalizes into pendingPhoneNumber, phoneVerified remains false
        String digits = "98765" + String.format("%05d", SEQ.getAndIncrement() % 100_000L);
        String formatted = "(+91) " + digits.substring(0, 5) + "-" + digits.substring(5);
        String canonical = "+91" + digits;
        String recEmail = uniqueEmail("rec_phone");

        RegisterRequest recReq = new RegisterRequest();
        recReq.setFullName("Priya Recruiter");
        recReq.setEmail(recEmail);
        recReq.setPhoneNumber(formatted);
        recReq.setPassword("StrongPass@123");
        recReq.setRole("RECRUITER");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RECRUITER"))
                .andExpect(jsonPath("$.phoneVerified").value(false))
                .andExpect(jsonPath("$.pendingPhoneNumber").value(canonical));

        User savedRec = userRepository.findByEmail(recEmail).orElseThrow();
        assertNull(savedRec.getPhoneNumber(), "Unverified phone must NOT be stored in verified users.phone_number");
        assertEquals(canonical, savedRec.getPendingPhoneNumber());
        assertFalse(savedRec.isPhoneVerified());
        assertFalse(savedRec.isPhoneOnboardingRequired());
    }

    @Test
    void multiplePendingClaimsDoNotBlockEachOther_whileVerifiedPhoneBlocksDuplicateRegistrationWith409() throws Exception {
        String sharedDigits = "98766" + String.format("%05d", SEQ.getAndIncrement() % 100_000L);
        String canonical = "+91" + sharedDigits;

        RegisterRequest r1 = new RegisterRequest();
        r1.setFullName("Claimant One");
        r1.setEmail(uniqueEmail("claim1"));
        r1.setPhoneNumber(sharedDigits);
        r1.setPassword("StrongPass@123");
        r1.setRole("STUDENT");

        RegisterRequest r2 = new RegisterRequest();
        r2.setFullName("Claimant Two");
        r2.setEmail(uniqueEmail("claim2"));
        r2.setPhoneNumber("+91 " + sharedDigits);
        r2.setPassword("StrongPass@123");
        r2.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(r1)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(r2)))
                .andExpect(status().isOk());

        // Real verified phone owner exists -> registration with that verified number returns 409
        String verifiedPhone = nextPhone();
        userRepository.save(User.builder()
                .email(uniqueEmail("verified_owner"))
                .phoneNumber(verifiedPhone)
                .phoneVerified(true)
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .build());

        RegisterRequest dupVerified = new RegisterRequest();
        dupVerified.setFullName("Attacker");
        dupVerified.setEmail(uniqueEmail("attacker_phone"));
        dupVerified.setPhoneNumber(verifiedPhone);
        dupVerified.setPassword("StrongPass@123");
        dupVerified.setRole("STUDENT");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupVerified)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("This mobile number is already registered with another account."));
    }

    @Test
    void firstTimeGoogleUserRequiresPhoneOnboarding_whileLegacyGoogleUserBypassesOnboarding() throws Exception {
        // 1. New first-time Google user
        String newGoogleEmail = uniqueEmail("new_google_onboard");
        when(firebaseTokenVerifier.verifyToken("new-google-token"))
                .thenReturn(new FirebaseUserData("uid-new-1", newGoogleEmail, "Ananya Google", true));

        MvcResult loginRes = mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FirebaseLoginRequest("new-google-token"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.onboardingToken").isNotEmpty())
                .andExpect(jsonPath("$.requiresPhoneOnboarding").value(true))
                .andExpect(jsonPath("$.phoneVerified").value(false))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String jwt = loginJson.get("onboardingToken").asText();

        // A restricted onboarding token cannot authenticate normal APIs.
        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized());

        // Normal authenticated endpoints reject the restricted token.
        mockMvc.perform(get("/api/auth/account/phone-status")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized());

        // Disallowed country code rejected during onboarding
        mockMvc.perform(post("/api/auth/onboarding/mobile")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest("+14155552671"))))
                .andExpect(status().isBadRequest());

        // Submitting a valid number requests OTP but does not complete onboarding.
        String digits = "98767" + String.format("%05d", SEQ.getAndIncrement() % 100_000L);
        String formatted = digits.substring(0, 5) + "-" + digits.substring(5);
        String canonical = "+91" + digits;
        when(smsService.sendOtp(anyString(), anyString())).thenReturn(true);

        mockMvc.perform(post("/api/auth/onboarding/mobile")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MobileOtpRequest(formatted))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresPhoneOnboarding").value(true))
                .andExpect(jsonPath("$.phoneVerified").value(false))
                .andExpect(jsonPath("$.pendingPhoneNumber").value(canonical))
                .andExpect(jsonPath("$.token").doesNotExist());

        User onboarded = userRepository.findByEmail(newGoogleEmail).orElseThrow();
        assertNull(onboarded.getPhoneNumber());
        assertEquals(canonical, onboarded.getPendingPhoneNumber());
        assertFalse(onboarded.isPhoneVerified());
        assertTrue(onboarded.isPhoneOnboardingRequired());

        org.mockito.ArgumentCaptor<String> otpCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(smsService).sendOtp(eq(canonical), otpCaptor.capture());
        String otp = otpCaptor.getValue().replaceFirst("(?s).*code is (\\d{6})\\..*", "$1");
        MvcResult verification = mockMvc.perform(post("/api/auth/onboarding/mobile/verify-otp")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.placement.dto.MobileOtpVerifyRequest(canonical, otp))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresPhoneOnboarding").value(false))
                .andExpect(jsonPath("$.phoneVerified").value(true))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        String accessToken = objectMapper.readTree(verification.getResponse().getContentAsString())
                .get("token").asText();

        onboarded = userRepository.findByEmail(newGoogleEmail).orElseThrow();
        assertEquals(canonical, onboarded.getPhoneNumber());
        assertNull(onboarded.getPendingPhoneNumber());
        assertTrue(onboarded.isPhoneVerified());
        assertFalse(onboarded.isPhoneOnboardingRequired());

        // Normal access is issued only after successful phone OTP verification.
        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        MvcResult repeatLogin = mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FirebaseLoginRequest("new-google-token"))))
                .andReturn();
        assertEquals(200, repeatLogin.getResponse().getStatus(),
                repeatLogin.getResponse().getContentAsString());
        JsonNode repeatLoginJson = objectMapper.readTree(repeatLogin.getResponse().getContentAsString());
        assertFalse(repeatLoginJson.get("requiresPhoneOnboarding").asBoolean());
        assertTrue(repeatLoginJson.get("token").isTextual());

        // 2. Existing legacy Google/registered user (onboardingCompleted == null) is never blocked
        String legacyEmail = uniqueEmail("legacy_google");
        userRepository.save(User.builder()
                .email(legacyEmail)
                .fullName("Legacy User")
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .onboardingCompleted(null)
                .build());

        when(firebaseTokenVerifier.verifyToken("legacy-google-token"))
                .thenReturn(new FirebaseUserData("uid-legacy-1", legacyEmail, "Legacy User", true));

        MvcResult legacyRes = mockMvc.perform(post("/api/auth/firebase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FirebaseLoginRequest("legacy-google-token"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresPhoneOnboarding").value(false))
                .andReturn();

        String legacyJwt = objectMapper.readTree(legacyRes.getResponse().getContentAsString()).get("token").asText();
        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + legacyJwt))
                .andExpect(status().isOk());
    }

    @Test
    void oldNormalTokenCannotReachResumeOrStudentApiAfterOnboardingBecomesRequired() throws Exception {
        User user = userRepository.saveAndFlush(User.builder()
                .email(uniqueEmail("stale_token"))
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .onboardingCompleted(true)
                .build());
        String oldToken = jwtUtil.generateToken(AppUserDetails.from(user));

        user.setOnboardingCompleted(false);
        userRepository.saveAndFlush(user);

        mockMvc.perform(get("/api/resumes/student/123456")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PHONE_ONBOARDING_REQUIRED"));

        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PHONE_ONBOARDING_REQUIRED"));
    }

    @Test
    void resumeEndpointEnforcesOwnershipAndAllowsFullyOnboardedRoles() throws Exception {
        User recruiter = saveEnabledUser("resume_recruiter", User.Role.RECRUITER, true);
        User unrelatedRecruiter = saveEnabledUser("resume_unrelated", User.Role.RECRUITER, true);
        User student = saveEnabledUser("resume_student", User.Role.STUDENT, true);
        User otherStudent = saveEnabledUser("resume_other_student", User.Role.STUDENT, true);
        User admin = saveEnabledUser("resume_admin", User.Role.ADMIN, true);

        StudentProfile profile = studentProfileRepository.save(StudentProfile.builder()
                .user(student)
                .fullName("Resume Candidate")
                .resumeUrl("/uploads/resumes/release-test.pdf")
                .build());
        Company company = companyRepository.save(Company.builder()
                .name("Resume Access Test Company")
                .industry("Technology")
                .recruiter(recruiter)
                .build());
        Job job = jobRepository.save(Job.builder()
                .title("Resume Access Test Job")
                .description("Test application ownership")
                .location("Remote")
                .employmentType("FULL_TIME")
                .deadline(java.time.LocalDateTime.now().plusDays(1))
                .company(company)
                .recruiter(recruiter)
                .status("ACTIVE")
                .build());
        applicationRepository.save(Application.builder()
                .student(profile)
                .job(job)
                .status("APPLIED")
                .build());

        when(fileStorageService.loadAsResource("/uploads/resumes/release-test.pdf"))
                .thenReturn(Optional.of(new FileStorageService.LoadedResume(
                        new ByteArrayResource(new byte[]{'%', 'P', 'D', 'F', '-'}),
                        "release-test.pdf")));

        mockMvc.perform(get("/api/resumes/student/" + profile.getId())
                        .header("Authorization", "Bearer " + jwtUtil.generateToken(AppUserDetails.from(recruiter))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/resumes/student/" + profile.getId())
                        .header("Authorization", "Bearer "
                                + jwtUtil.generateToken(AppUserDetails.from(unrelatedRecruiter))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/resumes/student/" + profile.getId())
                        .header("Authorization", "Bearer " + jwtUtil.generateToken(AppUserDetails.from(student))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/resumes/student/" + profile.getId())
                        .header("Authorization", "Bearer " + jwtUtil.generateToken(AppUserDetails.from(otherStudent))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/resumes/student/" + profile.getId())
                        .header("Authorization", "Bearer " + jwtUtil.generateToken(AppUserDetails.from(admin))))
                .andExpect(status().isOk());
    }

    @Test
    void legacyVerifiedUserCanLoginAndAccessOwnResume() throws Exception {
        String email = uniqueEmail("legacy_login_resume");
        User legacyUser = userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .phoneNumber(nextPhone())
                .phoneVerified(true)
                .onboardingCompleted(null)
                .build());
        StudentProfile profile = studentProfileRepository.save(StudentProfile.builder()
                .user(legacyUser)
                .fullName("Legacy Student")
                .resumeUrl("/uploads/resumes/legacy-test.pdf")
                .build());
        when(fileStorageService.loadAsResource("/uploads/resumes/legacy-test.pdf"))
                .thenReturn(Optional.of(new FileStorageService.LoadedResume(
                        new ByteArrayResource(new byte[]{'%', 'P', 'D', 'F', '-'}),
                        "legacy-test.pdf")));

        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword("StrongPass@123");
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.onboardingToken").doesNotExist())
                .andReturn();
        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/resumes/student/" + profile.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    private User saveEnabledUser(String prefix, User.Role role, boolean onboardingComplete) {
        return userRepository.saveAndFlush(User.builder()
                .email(uniqueEmail(prefix))
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(role)
                .enabled(true)
                .emailVerified(true)
                .phoneVerified(onboardingComplete)
                .onboardingCompleted(onboardingComplete)
                .build());
    }
}
