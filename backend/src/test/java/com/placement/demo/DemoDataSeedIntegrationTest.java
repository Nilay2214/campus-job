package com.placement.demo;

import com.placement.config.AppUserDetails;
import com.placement.config.JwtUtil;
import com.placement.dto.AdminAnalyticsDTO;
import com.placement.dto.AdminCompanyDTO;
import com.placement.dto.AdminDashboardStatsDTO;
import com.placement.dto.AdminReportDTO;
import com.placement.dto.AdminUserDTO;
import com.placement.dto.DemoDataSeedSummary;
import com.placement.dto.JobDTO;
import com.placement.dto.JobSearchCriteria;
import com.placement.entity.Application;
import com.placement.entity.Company;
import com.placement.entity.Job;
import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.event.UserRegisteredEvent;
import com.placement.event.VerificationEmailRequestedEvent;
import com.placement.repository.ApplicationRepository;
import com.placement.repository.CompanyRepository;
import com.placement.repository.EmailVerificationTokenRepository;
import com.placement.repository.JobRepository;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import com.placement.repository.SmsOutboxMessageRepository;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import com.placement.service.AdminService;
import com.placement.service.AuthService;
import com.placement.service.EmailVerificationEventListener;
import com.placement.service.JobService;
import com.placement.service.SmsService;
import com.placement.service.WelcomeEmailEventListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DemoDataSeedIntegrationTest {

    private static final Set<String> VALID_APP_STATUSES = Set.of("PENDING", "SHORTLISTED", "SELECTED", "REJECTED");

    @Autowired
    private DemoDataSeedService demoDataSeedService;

    @Autowired
    private AdminService adminService;

    @Autowired
    private AuthService authService;

    @Autowired
    private JobService jobService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private WelcomeEmailEventListener welcomeEmailEventListener;

    @Autowired
    private EmailVerificationEventListener emailVerificationEventListener;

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
    private EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private MobileOtpTokenRepository mobileOtpTokenRepository;

    @Autowired
    private SmsOutboxMessageRepository smsOutboxMessageRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JavaMailSender mailSender;

    @MockBean
    private SmsService smsService;

    @BeforeEach
    void cleanDatabase() {
        applicationRepository.deleteAll();
        jobRepository.deleteAll();
        companyRepository.deleteAll();
        studentProfileRepository.deleteAll();
        emailVerificationTokenRepository.deleteAll();
        passwordResetTokenRepository.deleteAll();
        mobileOtpTokenRepository.deleteAll();
        smsOutboxMessageRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void fullDemoSeedLifecycle_dryRunSeedIdempotencyAnalyticsAuthGuardAndRollbackIsolation() throws Exception {
        // 1. Seed genuine accounts/records BEFORE running demo seeder
        User genuineStudentUser = userRepository.save(User.builder()
                .fullName("Real Student User")
                .email("genuine.student@example.com")
                .phoneNumber("+919800000001")
                .phoneVerified(true)
                .onboardingCompleted(Boolean.TRUE)
                .password(passwordEncoder.encode("RealPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(Boolean.TRUE)
                .demoData(false)
                .build());
        StudentProfile genuineProfile = studentProfileRepository.save(StudentProfile.builder()
                .user(genuineStudentUser)
                .fullName("Real Student User")
                .branch("CSE")
                .cgpa("8.90")
                .demoData(false)
                .build());

        User genuineRecruiterUser = userRepository.save(User.builder()
                .fullName("Real Recruiter User")
                .email("genuine.recruiter@example.com")
                .password(passwordEncoder.encode("RealPass@123"))
                .role(User.Role.RECRUITER)
                .enabled(true)
                .emailVerified(Boolean.TRUE)
                .onboardingCompleted(Boolean.TRUE)
                .demoData(false)
                .build());
        Company genuineCompany = companyRepository.save(Company.builder()
                .name("Genuine Real Tech Corp")
                .industry("Software")
                .location("Pune, Maharashtra")
                .website("https://real-corp.example.com")
                .recruiter(genuineRecruiterUser)
                .demoData(false)
                .build());
        Job genuineJob = jobRepository.save(Job.builder()
                .title("Real Campus Engineer")
                .description("Genuine role")
                .location("Pune")
                .employmentType("FULL_TIME")
                .workMode("ONSITE")
                .deadline(LocalDateTime.now().plusDays(45))
                .salaryMin(new BigDecimal("600000"))
                .salaryMax(new BigDecimal("900000"))
                .status("ACTIVE")
                .company(genuineCompany)
                .recruiter(genuineRecruiterUser)
                .demoData(false)
                .build());
        applicationRepository.save(Application.builder()
                .student(genuineProfile)
                .job(genuineJob)
                .status("SELECTED")
                .demoData(false)
                .build());

        // 2. Dry-run accurately predicts full batch without inserting rows
        DemoDataSeedSummary dryRunBefore = demoDataSeedService.dryRun(IndianDemoCatalog.DEFAULT_BATCH_ID);
        assertTrue(dryRunBefore.isDryRun());
        assertEquals(550, dryRunBefore.getStudentsInserted());
        assertEquals(550, dryRunBefore.getStudentProfilesInserted());
        assertEquals(75, dryRunBefore.getRecruitersInserted());
        assertEquals(75, dryRunBefore.getCompaniesInserted());
        assertEquals(180, dryRunBefore.getJobsInserted());
        assertEquals(1000, dryRunBefore.getApplicationsInserted());
        assertEquals(2L, userRepository.count());

        // 3. Execute demo seed & assert exact dataset quantities + genuine preservation
        DemoDataSeedSummary seedResult = demoDataSeedService.executeSeed(IndianDemoCatalog.DEFAULT_BATCH_ID);
        assertFalse(seedResult.isDryRun());
        assertEquals(550, seedResult.getStudentsInserted());
        assertEquals(75, seedResult.getRecruitersInserted());
        assertEquals(75, seedResult.getCompaniesInserted());
        assertEquals(180, seedResult.getJobsInserted());
        assertEquals(1000, seedResult.getApplicationsInserted());

        assertEquals(550L, userRepository.countByDemoDataTrueAndRole(User.Role.STUDENT));
        assertEquals(75L, userRepository.countByDemoDataTrueAndRole(User.Role.RECRUITER));
        assertEquals(550L, studentProfileRepository.countByDemoDataTrue());
        assertEquals(75L, companyRepository.countByDemoDataTrue());
        assertEquals(180L, jobRepository.countByDemoDataTrue());
        assertEquals(1000L, applicationRepository.countByDemoDataTrue());

        // Total counts include the 1 genuine record per type + demo batch
        assertEquals(627L, userRepository.count());
        assertEquals(551L, studentProfileRepository.count());
        assertEquals(76L, companyRepository.count());
        assertEquals(181L, jobRepository.count());
        assertEquals(1001L, applicationRepository.count());

        // Zero emails or SMS dispatched during seeding
        verifyNoInteractions(mailSender);
        verifyNoInteractions(smsService);
        assertEquals(0L, emailVerificationTokenRepository.count());
        assertEquals(0L, passwordResetTokenRepository.count());
        assertEquals(0L, mobileOtpTokenRepository.count());
        assertEquals(0L, smsOutboxMessageRepository.count());

        // 4. Verify relationship integrity and zero duplicate student/job applications
        List<Application> demoApps = applicationRepository.findByDemoDataTrueAndDemoBatchId(IndianDemoCatalog.DEFAULT_BATCH_ID);
        assertEquals(1000, demoApps.size());
        Set<String> seenPairs = new HashSet<>();
        for (Application app : demoApps) {
            assertTrue(app.isDemoData());
            assertNotNull(app.getStudent());
            assertNotNull(app.getJob());
            assertNotEquals("DRAFT", app.getJob().getStatus());
            assertTrue(VALID_APP_STATUSES.contains(app.getStatus()), "Unexpected status: " + app.getStatus());
            assertTrue(seenPairs.add(app.getStudent().getId() + ":" + app.getJob().getId()),
                    "Duplicate demo student-job pair detected");
        }

        // 5. Verify idempotency: running seed a second time inserts 0 duplicates
        DemoDataSeedSummary secondSeed = demoDataSeedService.executeSeed(IndianDemoCatalog.DEFAULT_BATCH_ID);
        assertEquals(0, secondSeed.getStudentsInserted());
        assertEquals(0, secondSeed.getStudentProfilesInserted());
        assertEquals(0, secondSeed.getRecruitersInserted());
        assertEquals(0, secondSeed.getCompaniesInserted());
        assertEquals(0, secondSeed.getJobsInserted());
        assertEquals(0, secondSeed.getApplicationsInserted());

        DemoDataSeedSummary dryRunAfter = demoDataSeedService.dryRun(IndianDemoCatalog.DEFAULT_BATCH_ID);
        assertEquals(0, dryRunAfter.getStudentsInserted());
        assertEquals(0, dryRunAfter.getApplicationsInserted());
        assertEquals(1001L, applicationRepository.count());

        // 6. Verify demo accounts cannot authenticate through ANY flow & receive zero emails
        String sampleDemoStudent = "student0001@" + IndianDemoCatalog.DEMO_EMAIL_DOMAIN;
        String sampleDemoRecruiter = "recruiter0001@" + IndianDemoCatalog.DEMO_EMAIL_DOMAIN;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + sampleDemoStudent + "\",\"password\":\"Anything@123\"}"))
                .andExpect(status().is4xxClientError());

        assertThrows(DisabledException.class, () ->
                authService.processOAuthPostLogin(sampleDemoStudent, "Hack Name", "gid-1", "google"));

        assertThrows(DisabledException.class, () ->
                authService.completePhoneOnboarding(sampleDemoRecruiter, "+919876543210"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Fake Demo\",\"email\":\"student9999@" + IndianDemoCatalog.DEMO_EMAIL_DOMAIN
                                + "\",\"phoneNumber\":\"+919876543210\",\"password\":\"StrongPass@123\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isBadRequest());

        // Forgot password & resend verification emit ZERO tokens and ZERO emails for demo accounts
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + sampleDemoStudent + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + sampleDemoStudent + "\"}"))
                .andExpect(status().isOk());
        welcomeEmailEventListener.dispatchWelcomeEmail(new UserRegisteredEvent(999L, sampleDemoStudent, "Demo", User.Role.STUDENT));
        emailVerificationEventListener.dispatchVerificationEmail(
                new VerificationEmailRequestedEvent(999L, sampleDemoStudent, "Demo", User.Role.STUDENT, "tok123", 24));
        verifyNoInteractions(mailSender);
        assertEquals(0L, passwordResetTokenRepository.count());
        assertEquals(0L, emailVerificationTokenRepository.count());

        // Even a JWT minted with demo subject is rejected by JwtAuthenticationFilter
        User demoUserEntity = userRepository.findByEmail(sampleDemoStudent).orElseThrow();
        String forgedDemoJwt = jwtUtil.generateToken(AppUserDetails.from(demoUserEntity));
        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + forgedDemoJwt))
                .andExpect(status().isUnauthorized());

        // 7. Verify Admin KPIs, Analytics & DTO demo labels keep genuine data separate
        AdminDashboardStatsDTO stats = adminService.getDashboardStats();
        assertEquals(1L, stats.getTotalStudents());
        assertEquals(1L, stats.getTotalRecruiters());
        assertEquals(1L, stats.getTotalCompanies());
        assertEquals(1L, stats.getTotalJobs());
        assertEquals(1L, stats.getTotalApplications());
        assertEquals(1L, stats.getSelectedPlacements());

        assertEquals(550L, stats.getDemoStudents());
        assertEquals(75L, stats.getDemoRecruiters());
        assertEquals(75L, stats.getDemoCompanies());
        assertEquals(180L, stats.getDemoJobs());
        assertEquals(1000L, stats.getDemoApplications());

        AdminAnalyticsDTO genuineAnalytics = adminService.getAnalytics(false);
        assertEquals(1L, genuineAnalytics.getTopCompanies().size());
        AdminAnalyticsDTO combinedAnalytics = adminService.getAnalytics(true);
        assertEquals(10L, combinedAnalytics.getTopCompanies().size());

        AdminReportDTO genuineReport = adminService.getReport(false);
        assertEquals(1L, genuineReport.getTotalStudents());
        assertEquals(1L, genuineReport.getTotalApplications());
        AdminReportDTO combinedReport = adminService.getReport(true);
        assertEquals(551L, combinedReport.getTotalStudents());
        assertEquals(1001L, combinedReport.getTotalApplications());

        List<AdminUserDTO> adminUsers = adminService.listUsers();
        assertEquals(625L, adminUsers.stream().filter(AdminUserDTO::isDemoData).count());
        assertEquals(2L, adminUsers.stream().filter(u -> !u.isDemoData()).count());

        List<AdminCompanyDTO> adminCompanies = adminService.listCompanies();
        assertEquals(75L, adminCompanies.stream().filter(AdminCompanyDTO::isDemoData).count());
        assertEquals(1L, adminCompanies.stream().filter(c -> !c.isDemoData()).count());

        Page<JobDTO> discoveryPage = jobService.getAllJobs(
                JobSearchCriteria.builder()
                        .pageNumber(0)
                        .pageSize(20)
                        .sortBy("createdAt")
                        .sortDirection("desc")
                        .build()
        );
        assertTrue(discoveryPage.getTotalElements() >= 150);
        assertTrue(discoveryPage.getContent().stream().anyMatch(JobDTO::isDemoData));

        // 8. Verify AdminDemoSeedController is protected and disabled by default
        mockMvc.perform(post("/api/admin/demo-seed/execute"))
                .andExpect(status().isUnauthorized());

        // 9. Controlled rollback deletes ONLY demo batch & preserves ALL genuine records
        DemoDataSeedSummary rollback = demoDataSeedService.rollbackBatch(IndianDemoCatalog.DEFAULT_BATCH_ID);
        assertTrue(rollback.isRollback());
        assertEquals(1000L, rollback.getDeletedApplications());
        assertEquals(180L, rollback.getDeletedJobs());
        assertEquals(75L, rollback.getDeletedCompanies());
        assertEquals(550L, rollback.getDeletedStudentProfiles());
        assertEquals(625L, rollback.getDeletedUsers());

        assertEquals(2L, userRepository.count());
        assertEquals(1L, studentProfileRepository.count());
        assertEquals(1L, companyRepository.count());
        assertEquals(1L, jobRepository.count());
        assertEquals(1L, applicationRepository.count());
        assertTrue(userRepository.existsByEmail("genuine.student@example.com"));
        assertTrue(userRepository.existsByEmail("genuine.recruiter@example.com"));
    }

    @Test
    @WithMockUser(username = "admin@example.com", roles = {"ADMIN"})
    void adminDemoSeedEndpoint_allowsReadOnlyDryRunAndFailsClosedOnExecuteWhenFlagDisabled() throws Exception {
        mockMvc.perform(get("/api/admin/demo-seed/dry-run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dryRun").value(true))
                .andExpect(jsonPath("$.targetStudents").value(550))
                .andExpect(jsonPath("$.targetRecruiters").value(75))
                .andExpect(jsonPath("$.targetCompanies").value(75))
                .andExpect(jsonPath("$.targetJobs").value(180))
                .andExpect(jsonPath("$.targetApplications").value(1000));

        mockMvc.perform(post("/api/admin/demo-seed/execute"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    @WithMockUser(username = "student@example.com", roles = {"STUDENT"})
    void adminDemoSeedEndpoint_rejectsNonAdminUsers() throws Exception {
        mockMvc.perform(get("/api/admin/demo-seed/dry-run"))
                .andExpect(status().isForbidden());
    }
}
