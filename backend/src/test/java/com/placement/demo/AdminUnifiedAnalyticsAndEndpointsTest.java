package com.placement.demo;

import com.placement.config.AppUserDetails;
import com.placement.config.JwtUtil;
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
import com.placement.service.SmsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AdminUnifiedAnalyticsAndEndpointsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DemoDataSeedService demoDataSeedService;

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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @MockBean
    private JavaMailSender mailSender;

    @MockBean
    private SmsService smsService;

    private String adminJwt;
    private String studentJwt;
    private String recruiterJwt;

    private User genuineStudentUser;
    private User genuineRecruiterUser;
    private Company genuineCompany;
    private Job genuineActiveJob;
    private Job genuineClosedJob;
    private Job genuineDraftJob;
    private Application genuinePendingApp;
    private Application practiceSelectedApp;
    private Job demoActiveJob;
    private Job demoClosedJob;
    private Job demoDraftJob;
    private User demoRecruiterUser;

    @BeforeEach
    void setupFixture() {
        applicationRepository.deleteAll();
        jobRepository.deleteAll();
        companyRepository.deleteAll();
        studentProfileRepository.deleteAll();
        userRepository.deleteAll();

        User adminUser = userRepository.save(User.builder()
                .fullName("Platform Admin")
                .email("admin.unified@example.com")
                .phoneNumber("+919800001001")
                .phoneVerified(true)
                .onboardingCompleted(true)
                .password(passwordEncoder.encode("AdminPass@123"))
                .role(User.Role.ADMIN)
                .enabled(true)
                .emailVerified(true)
                .demoData(false)
                .build());
        adminJwt = jwtUtil.generateToken(AppUserDetails.from(adminUser));

        genuineStudentUser = userRepository.save(User.builder()
                .fullName("Ananya Deshmukh")
                .email("ananya.unified@example.com")
                .phoneNumber("+919800001002")
                .phoneVerified(true)
                .onboardingCompleted(true)
                .password(passwordEncoder.encode("StudPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .demoData(false)
                .build());
        studentJwt = jwtUtil.generateToken(AppUserDetails.from(genuineStudentUser));

        StudentProfile studentProfile = studentProfileRepository.save(StudentProfile.builder()
                .user(genuineStudentUser)
                .fullName("Ananya Deshmukh")
                .department("Computer Engineering")
                .branch("CSE")
                .cgpa("9.10")
                .skills("Java, Spring Boot, React")
                .graduationYear("2026")
                .collegeName("COEP Tech")
                .preferredRole("Backend Engineer")
                .demoData(false)
                .build());

        genuineRecruiterUser = userRepository.save(User.builder()
                .fullName("Rohan Kulkarni")
                .email("rohan.unified@example.com")
                .phoneNumber("+919800001003")
                .phoneVerified(true)
                .onboardingCompleted(true)
                .password(passwordEncoder.encode("RecPass@123"))
                .role(User.Role.RECRUITER)
                .enabled(true)
                .emailVerified(true)
                .demoData(false)
                .build());
        recruiterJwt = jwtUtil.generateToken(AppUserDetails.from(genuineRecruiterUser));

        genuineCompany = companyRepository.save(Company.builder()
                .name("Verified Core Systems")
                .industry("Enterprise Software")
                .location("Pune")
                .website("https://verified-core.example.com")
                .companySize("201-500")
                .recruiter(genuineRecruiterUser)
                .demoData(false)
                .build());

        genuineActiveJob = jobRepository.save(Job.builder()
                .title("Backend Java Developer")
                .description("Spring Boot microservices role")
                .location("Pune")
                .employmentType("FULL_TIME")
                .workMode("HYBRID")
                .salaryMin(new BigDecimal("800000"))
                .salaryMax(new BigDecimal("1200000"))
                .deadline(LocalDateTime.now().plusDays(20))
                .status("ACTIVE")
                .company(genuineCompany)
                .recruiter(genuineRecruiterUser)
                .demoData(false)
                .build());

        genuineClosedJob = jobRepository.save(Job.builder()
                .title("Closed QA Analyst")
                .description("Closed role")
                .location("Mumbai")
                .employmentType("INTERNSHIP")
                .workMode("ONSITE")
                .salaryMin(new BigDecimal("300000"))
                .salaryMax(new BigDecimal("400000"))
                .deadline(LocalDateTime.now().plusDays(15))
                .status("CLOSED")
                .company(genuineCompany)
                .recruiter(genuineRecruiterUser)
                .demoData(false)
                .build());

        genuineDraftJob = jobRepository.save(Job.builder()
                .title("Draft Platform Architect")
                .description("Draft role")
                .location("Bengaluru")
                .employmentType("CONTRACT")
                .workMode("REMOTE")
                .salaryMin(new BigDecimal("1400000"))
                .salaryMax(new BigDecimal("1800000"))
                .deadline(LocalDateTime.now().plusDays(30))
                .status("DRAFT")
                .company(genuineCompany)
                .recruiter(genuineRecruiterUser)
                .demoData(false)
                .build());

        // Seed 550 demo students, 75 demo recruiters/companies, 180 demo jobs, 1000 demo applications
        demoDataSeedService.executeSeed(IndianDemoCatalog.DEFAULT_BATCH_ID);

        List<Job> demoJobs = jobRepository.findByDemoDataTrueAndDemoBatchId(IndianDemoCatalog.DEFAULT_BATCH_ID);
        demoActiveJob = demoJobs.stream().filter(j -> "ACTIVE".equals(j.getStatus())).findFirst().orElseThrow();
        demoClosedJob = demoJobs.stream().filter(j -> "CLOSED".equals(j.getStatus())).findFirst().orElseThrow();
        demoDraftJob = demoJobs.stream().filter(j -> "DRAFT".equals(j.getStatus())).findFirst().orElseThrow();
        demoRecruiterUser = demoActiveJob.getRecruiter();

        genuinePendingApp = applicationRepository.save(Application.builder()
                .student(studentProfile)
                .job(genuineActiveJob)
                .status("PENDING")
                .demoData(false)
                .practiceApplication(false)
                .build());

        // Practice application explicitly carries BOTH demoData=true and practiceApplication=true
        // to ensure unified aggregation counts it ONCE, never twice.
        practiceSelectedApp = applicationRepository.save(Application.builder()
                .student(studentProfile)
                .job(demoActiveJob)
                .status("SELECTED")
                .demoData(true)
                .practiceApplication(true)
                .build());
    }

    @Test
    void unifiedDashboardAnalyticsAndReports_aggregateAllRecordsWithoutDoubleCounting() throws Exception {
        long dbApps = applicationRepository.count();
        long dbPending = applicationRepository.findAll().stream().filter(a -> "PENDING".equals(a.getStatus())).count();
        long dbShortlisted = applicationRepository.findAll().stream().filter(a -> "SHORTLISTED".equals(a.getStatus())).count();
        long dbRejected = applicationRepository.findAll().stream().filter(a -> "REJECTED".equals(a.getStatus())).count();
        long dbSelected = applicationRepository.findAll().stream().filter(a -> "SELECTED".equals(a.getStatus())).count();

        assertEquals(1002L, dbApps);
        assertEquals(dbPending + dbShortlisted + dbRejected + dbSelected, dbApps);

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalStudents").value(551))
                .andExpect(jsonPath("$.totalRecruiters").value(76))
                .andExpect(jsonPath("$.totalAdmins").value(1))
                .andExpect(jsonPath("$.totalCompanies").value(76))
                .andExpect(jsonPath("$.totalJobs").value(183))
                .andExpect(jsonPath("$.activeJobs").value(151))
                .andExpect(jsonPath("$.closedJobs").value(21))
                .andExpect(jsonPath("$.draftJobs").value(11))
                .andExpect(jsonPath("$.totalApplications").value(dbApps))
                .andExpect(jsonPath("$.pendingApplications").value(dbPending))
                .andExpect(jsonPath("$.shortlistedApplications").value(dbShortlisted))
                .andExpect(jsonPath("$.rejectedApplications").value(dbRejected))
                .andExpect(jsonPath("$.selectedPlacements").value(dbSelected));

        mockMvc.perform(get("/api/admin/analytics")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationsByStatus.PENDING").value(dbPending))
                .andExpect(jsonPath("$.applicationsByStatus.SHORTLISTED").value(dbShortlisted))
                .andExpect(jsonPath("$.applicationsByStatus.REJECTED").value(dbRejected))
                .andExpect(jsonPath("$.applicationsByStatus.SELECTED").value(dbSelected))
                .andExpect(jsonPath("$.topCompanies", hasSize(10)))
                .andExpect(jsonPath("$.topCompanies[0].companyId", notNullValue()))
                .andExpect(jsonPath("$.jobsByType.FULL_TIME", greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/admin/reports")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalStudents").value(551))
                .andExpect(jsonPath("$.totalRecruiters").value(76))
                .andExpect(jsonPath("$.totalCompanies").value(76))
                .andExpect(jsonPath("$.totalJobs").value(183))
                .andExpect(jsonPath("$.activeJobs").value(151))
                .andExpect(jsonPath("$.closedJobs").value(21))
                .andExpect(jsonPath("$.draftJobs").value(11))
                .andExpect(jsonPath("$.totalApplications").value(dbApps))
                .andExpect(jsonPath("$.pendingApplications").value(dbPending))
                .andExpect(jsonPath("$.shortlistedApplications").value(dbShortlisted))
                .andExpect(jsonPath("$.rejectedApplications").value(dbRejected))
                .andExpect(jsonPath("$.selectedPlacements").value(dbSelected))
                .andExpect(jsonPath("$.topJobsByApplications", hasSize(10)))
                .andExpect(jsonPath("$.companiesByJobs[0].companyId", notNullValue()));
    }

    @Test
    void unifiedAdminListsFiltersAndDetails_workAcrossStatusesAndEnforceSecurity() throws Exception {
        // Authorization checks
        mockMvc.perform(get("/api/admin/jobs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/applications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/jobs").header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/applications").header("Authorization", "Bearer " + recruiterJwt))
                .andExpect(status().isForbidden());

        // Jobs list filters across ACTIVE, CLOSED, DRAFT + employmentType
        mockMvc.perform(get("/api/admin/jobs")
                        .param("pageSize", "10")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(183));

        mockMvc.perform(get("/api/admin/jobs")
                        .param("status", "ACTIVE")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(151));

        mockMvc.perform(get("/api/admin/jobs")
                        .param("status", "CLOSED")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(21));

        mockMvc.perform(get("/api/admin/jobs")
                        .param("status", "DRAFT")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(11));

        mockMvc.perform(get("/api/admin/jobs")
                        .param("employmentType", "CONTRACT")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(genuineDraftJob.getId()));

        // Applications list filters across statuses
        long selectedCount = applicationRepository.findAll().stream()
                .filter(a -> "SELECTED".equals(a.getStatus())).count();
        mockMvc.perform(get("/api/admin/applications")
                        .param("status", "SELECTED")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(selectedCount));

        // Detail endpoints (User, Company, Closed/Draft/Active Job, Application) with zero secret leaks
        MvcResult userDetailRes = mockMvc.perform(get("/api/admin/users/" + genuineStudentUser.getId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ananya.unified@example.com"))
                .andExpect(jsonPath("$.studentProfile.branch").value("CSE"))
                .andExpect(jsonPath("$.applications", hasSize(2)))
                .andReturn();
        assertFalse(userDetailRes.getResponse().getContentAsString().contains("password"));

        mockMvc.perform(get("/api/admin/users/" + genuineRecruiterUser.getId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companies", hasSize(1)))
                .andExpect(jsonPath("$.jobs", hasSize(3)));

        mockMvc.perform(get("/api/admin/companies/" + genuineCompany.getId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Verified Core Systems"))
                .andExpect(jsonPath("$.totalJobs").value(3));

        // Closed & Draft demo/genuine jobs load cleanly on Admin job detail endpoint
        mockMvc.perform(get("/api/admin/jobs/" + demoClosedJob.getId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(get("/api/admin/jobs/" + demoDraftJob.getId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));

        mockMvc.perform(get("/api/admin/applications/" + practiceSelectedApp.getId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(practiceSelectedApp.getId()))
                .andExpect(jsonPath("$.practiceApplication").value(true));

        // Demo account cannot be enabled by Admin and cannot login
        mockMvc.perform(patch("/api/admin/users/" + demoRecruiterUser.getId() + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + demoRecruiterUser.getEmail() + "\",\"password\":\"Pass@123\"}"))
                .andExpect(status().is4xxClientError());

        // Recruiter cannot mutate practice application
        mockMvc.perform(patch("/api/recruiters/applications/" + practiceSelectedApp.getId() + "/status")
                        .header("Authorization", "Bearer " + recruiterJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isNotFound());

        // Paginated & enriched student/recruiter lists with masked phone and month filtering
        String currentMonth = LocalDateTime.now().toString().substring(0, 7);
        MvcResult pagedStudents = mockMvc.perform(get("/api/admin/users/paged")
                        .param("role", "STUDENT")
                        .param("search", "ananya.unified@example.com")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].maskedPhone").value("+91 ******1002"))
                .andExpect(jsonPath("$.content[0].collegeName").value("COEP Tech"))
                .andExpect(jsonPath("$.content[0].department").value("Computer Engineering"))
                .andExpect(jsonPath("$.content[0].graduationYear").value("2026"))
                .andExpect(jsonPath("$.content[0].profileCompletionPercent", greaterThanOrEqualTo(70)))
                .andExpect(jsonPath("$.content[0].applicationCount").value(2))
                .andReturn();
        assertFalse(pagedStudents.getResponse().getContentAsString().contains("+919800001002"));

        mockMvc.perform(get("/api/admin/users/paged")
                        .param("role", "RECRUITER")
                        .param("search", "rohan.unified@example.com")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].companyName").value("Verified Core Systems"))
                .andExpect(jsonPath("$.content[0].jobsPostedCount").value(3))
                .andExpect(jsonPath("$.content[0].applicationsReceivedCount").value(1));

        // Paginated companies include activeJobCount, applicationCount, and recruiterId
        mockMvc.perform(get("/api/admin/companies/paged")
                        .param("search", "Verified Core Systems")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].recruiterId").value(genuineRecruiterUser.getId()))
                .andExpect(jsonPath("$.content[0].jobCount").value(3))
                .andExpect(jsonPath("$.content[0].activeJobCount").value(1))
                .andExpect(jsonPath("$.content[0].applicationCount").value(1));

        // Filter jobs and applications by recruiterId, studentUserId, and month
        mockMvc.perform(get("/api/admin/jobs")
                        .param("recruiterId", String.valueOf(genuineRecruiterUser.getId()))
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/admin/applications")
                        .param("recruiterId", String.valueOf(genuineRecruiterUser.getId()))
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].collegeName").value("COEP Tech"));

        mockMvc.perform(get("/api/admin/applications")
                        .param("studentUserId", String.valueOf(genuineStudentUser.getId()))
                        .param("month", currentMonth)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Analytics exposes studentGrowth and recruiterGrowth, and audit logs include target navigation metadata
        mockMvc.perform(get("/api/admin/analytics")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentGrowth", not(empty())))
                .andExpect(jsonPath("$.recruiterGrowth", not(empty())));

        mockMvc.perform(get("/api/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].targetType", notNullValue()))
                .andExpect(jsonPath("$[0].targetId", notNullValue()));
    }

    @Test
    void unifiedCsvExports_returnAllFilteredRowsWithoutDuplicatesOrSecrets() throws Exception {
        // Export all 1,002 applications cleanly across pages without duplicates or secrets
        MvcResult appsCsvRes = mockMvc.perform(get("/api/admin/applications/export")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/csv")))
                .andReturn();

        String appsCsv = appsCsvRes.getResponse().getContentAsString();
        List<String> appLines = Arrays.stream(appsCsv.split("\\r?\\n"))
                .filter(l -> !l.isBlank()).toList();
        assertEquals(1003, appLines.size()); // 1 header + 1,002 unique applications
        assertTrue(appLines.get(0).contains("\"Application ID\",\"Student Name\",\"Student Email\""));
        assertFalse(appsCsv.toLowerCase().contains("password"));
        assertFalse(appsCsv.toLowerCase().contains("token"));

        Set<String> uniqueFirstCols = new HashSet<>();
        for (int i = 1; i < appLines.size(); i++) {
            String firstCell = appLines.get(i).split(",", 2)[0];
            assertTrue(uniqueFirstCols.add(firstCell), "Duplicate application row in CSV export: " + firstCell);
        }

        // Filtered jobs CSV matches status filter across all matching pages (21 CLOSED jobs)
        MvcResult jobsCsvRes = mockMvc.perform(get("/api/admin/jobs/export")
                        .param("status", "CLOSED")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> jobLines = Arrays.stream(jobsCsvRes.getResponse().getContentAsString().split("\\r?\\n"))
                .filter(l -> !l.isBlank()).toList();
        assertEquals(22, jobLines.size()); // 1 header + 21 CLOSED jobs

        // Unified report export CSV contains full summary
        MvcResult reportCsvRes = mockMvc.perform(get("/api/admin/reports/export")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andReturn();
        String reportCsv = reportCsvRes.getResponse().getContentAsString();
        assertTrue(reportCsv.contains("\"Total Students\",\"\",\"551\""));
        assertTrue(reportCsv.contains("\"Total Applications\",\"\",\"1002\""));

        // Export students CSV respects role filter and masks mobile number without leaking raw secrets
        MvcResult studentsCsvRes = mockMvc.perform(get("/api/admin/users/export")
                        .param("role", "STUDENT")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andReturn();
        String studentsCsv = studentsCsvRes.getResponse().getContentAsString();
        List<String> studentLines = Arrays.stream(studentsCsv.split("\\r?\\n"))
                .filter(l -> !l.isBlank()).toList();
        assertEquals(552, studentLines.size()); // 1 header + 551 combined students
        assertTrue(studentsCsv.contains("+91 ******1002"));
        assertFalse(studentsCsv.contains("+919800001002"));

        // Export SELECTED applications CSV matches exact selected count
        long selectedCount = applicationRepository.findAll().stream()
                .filter(a -> "SELECTED".equals(a.getStatus())).count();
        MvcResult selectedCsvRes = mockMvc.perform(get("/api/admin/applications/export")
                        .param("status", "SELECTED")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andReturn();
        List<String> selectedLines = Arrays.stream(selectedCsvRes.getResponse().getContentAsString().split("\\r?\\n"))
                .filter(l -> !l.isBlank()).toList();
        assertEquals(selectedCount + 1, selectedLines.size());
    }
}
