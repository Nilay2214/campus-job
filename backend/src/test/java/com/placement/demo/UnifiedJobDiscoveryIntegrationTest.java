package com.placement.demo;

import com.placement.config.AppUserDetails;
import com.placement.config.JwtUtil;
import com.placement.dto.AdminAnalyticsDTO;
import com.placement.dto.AdminDashboardStatsDTO;
import com.placement.dto.AdminReportDTO;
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
import com.placement.service.AdminService;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class UnifiedJobDiscoveryIntegrationTest {

    private static final Pattern ID_FIELD_PATTERN = Pattern.compile("\"id\":(\\d+)");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DemoDataSeedService demoDataSeedService;

    @Autowired
    private AdminService adminService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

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

    @MockBean
    private JavaMailSender mailSender;

    @MockBean
    private SmsService smsService;

    private String studentJwt;
    private String recruiterJwt;
    private String otherRecruiterJwt;
    private String adminJwt;

    private Job genuineActiveJob;
    private Job demoActiveJob;
    private Job demoClosedJob;
    private Job demoDraftJob;

    @BeforeEach
    void setUp() {
        applicationRepository.deleteAll();
        jobRepository.deleteAll();
        companyRepository.deleteAll();
        studentProfileRepository.deleteAll();
        userRepository.deleteAll();

        User studentUser = userRepository.save(User.builder()
                .fullName("Asha Patwardhan")
                .email("asha.student@example.com")
                .phoneNumber("+919811111111")
                .phoneVerified(true)
                .onboardingCompleted(Boolean.TRUE)
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(Boolean.TRUE)
                .demoData(false)
                .build());
        studentProfileRepository.save(StudentProfile.builder()
                .user(studentUser)
                .fullName("Asha Patwardhan")
                .department("CSE")
                .branch("CSE")
                .cgpa("8.75")
                .skills("Java, Spring Boot, React")
                .graduationYear("2026")
                .resumeUrl("/uploads/resumes/asha.pdf")
                .demoData(false)
                .build());

        User recruiterUser = userRepository.save(User.builder()
                .fullName("Vikram Kulkarni")
                .email("vikram.recruiter@example.com")
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.RECRUITER)
                .enabled(true)
                .emailVerified(Boolean.TRUE)
                .onboardingCompleted(Boolean.TRUE)
                .demoData(false)
                .build());
        Company genuineCompany = companyRepository.save(Company.builder()
                .name("Verified Core Systems")
                .industry("Software Engineering")
                .location("Pune, Maharashtra")
                .website("https://verified-core.example.com")
                .recruiter(recruiterUser)
                .demoData(false)
                .build());
        genuineActiveJob = jobRepository.save(Job.builder()
                .title("Platform Java Engineer")
                .description("Genuine employer engineering role building cloud APIs.")
                .eligibility("B.Tech CS/IT >= 7.0 CGPA")
                .requiredSkills("Java, Spring Boot, Microservices")
                .location("Pune")
                .salaryMin(new BigDecimal("900000"))
                .salaryMax(new BigDecimal("1400000"))
                .employmentType("FULL_TIME")
                .workMode("HYBRID")
                .experience("0-2")
                .deadline(LocalDateTime.now().plusDays(40))
                .status("ACTIVE")
                .company(genuineCompany)
                .recruiter(recruiterUser)
                .demoData(false)
                .build());

        User otherRecruiter = userRepository.save(User.builder()
                .fullName("Meera Deshmukh")
                .email("other.recruiter@example.com")
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.RECRUITER)
                .enabled(true)
                .emailVerified(Boolean.TRUE)
                .onboardingCompleted(Boolean.TRUE)
                .demoData(false)
                .build());

        User adminUser = userRepository.save(User.builder()
                .fullName("TPO Admin")
                .email("tpo.admin@example.com")
                .password(passwordEncoder.encode("StrongPass@123"))
                .role(User.Role.ADMIN)
                .enabled(true)
                .emailVerified(Boolean.TRUE)
                .onboardingCompleted(Boolean.TRUE)
                .demoData(false)
                .build());

        studentJwt = jwtUtil.generateToken(AppUserDetails.from(studentUser));
        recruiterJwt = jwtUtil.generateToken(AppUserDetails.from(recruiterUser));
        otherRecruiterJwt = jwtUtil.generateToken(AppUserDetails.from(otherRecruiter));
        adminJwt = jwtUtil.generateToken(AppUserDetails.from(adminUser));

        demoDataSeedService.executeSeed(IndianDemoCatalog.DEFAULT_BATCH_ID);

        List<Job> demoJobs = jobRepository.findByDemoDataTrueAndDemoBatchId(IndianDemoCatalog.DEFAULT_BATCH_ID);
        demoActiveJob = demoJobs.stream().filter(j -> "ACTIVE".equals(j.getStatus())).findFirst().orElseThrow();
        demoClosedJob = demoJobs.stream().filter(j -> "CLOSED".equals(j.getStatus())).findFirst().orElseThrow();
        demoDraftJob = demoJobs.stream().filter(j -> "DRAFT".equals(j.getStatus())).findFirst().orElseThrow();
    }

    @Test
    void unifiedJobDiscovery_mergesActiveJobsWithoutDuplicatesAndSearchesAllFields() throws Exception {
        // 1 genuine ACTIVE + 150 demo ACTIVE = 151 total eligible ACTIVE jobs
        MvcResult page0 = mockMvc.perform(get("/api/students/jobs")
                        .param("pageNumber", "0")
                        .param("pageSize", "100")
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(151))
                .andExpect(jsonPath("$.content", hasSize(100)))
                .andReturn();

        MvcResult page1 = mockMvc.perform(get("/api/students/jobs")
                        .param("pageNumber", "1")
                        .param("pageSize", "100")
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(151))
                .andExpect(jsonPath("$.content", hasSize(51)))
                .andReturn();

        Set<Long> seenIds = new HashSet<>();
        Matcher m0 = ID_FIELD_PATTERN.matcher(page0.getResponse().getContentAsString());
        while (m0.find()) seenIds.add(Long.valueOf(m0.group(1)));
        Matcher m1 = ID_FIELD_PATTERN.matcher(page1.getResponse().getContentAsString());
        int page1Matches = 0;
        while (m1.find()) {
            page1Matches++;
            seenIds.add(Long.valueOf(m1.group(1)));
        }
        assertTrue(seenIds.contains(genuineActiveJob.getId()));
        assertTrue(seenIds.contains(demoActiveJob.getId()));
        assertFalse(seenIds.contains(demoClosedJob.getId()), "CLOSED demo job must stay hidden");
        assertFalse(seenIds.contains(demoDraftJob.getId()), "DRAFT demo job must stay hidden");
        assertTrue(page1Matches >= 51);

        // Search by genuine company name
        mockMvc.perform(get("/api/students/jobs")
                        .param("title", "Verified Core Systems")
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].demoData").value(false));

        // Search by fictional demo company name
        mockMvc.perform(get("/api/students/jobs")
                        .param("title", "Sahyadri Digital Labs")
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.content[0].demoData").value(true))
                .andExpect(jsonPath("$.content[0].company.demoData").value(true));

        // Search by skills across both genuine & practice jobs
        mockMvc.perform(get("/api/students/jobs")
                        .param("title", "Spring Boot")
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThan(1)));

        // Direct detail lookup rejects CLOSED and DRAFT jobs
        mockMvc.perform(get("/api/students/jobs/" + demoClosedJob.getId())
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/students/jobs/" + demoDraftJob.getId())
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/students/jobs/" + demoActiveJob.getId())
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demoData").value(true))
                .andExpect(jsonPath("$.company.demoData").value(true));
    }

    @Test
    void practiceAndGenuineApplications_enforceIsolationDuplicatesNotificationsAndMetrics() throws Exception {
        // Unauthenticated requests rejected
        mockMvc.perform(get("/api/students/jobs")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/applications/" + demoActiveJob.getId())).andExpect(status().isUnauthorized());

        // Non-student roles cannot apply
        mockMvc.perform(post("/api/applications/" + demoActiveJob.getId())
                        .header("Authorization", "Bearer " + recruiterJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/applications/" + demoActiveJob.getId())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isForbidden());

        // Apply to genuine job
        MvcResult genuineRes = mockMvc.perform(post("/api/applications/" + genuineActiveJob.getId())
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.practiceApplication").value(false))
                .andExpect(jsonPath("$.demoData").value(false))
                .andReturn();
        assertNotNull(genuineRes);

        // Apply to practice job
        MvcResult practiceRes = mockMvc.perform(post("/api/applications/" + demoActiveJob.getId())
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.practiceApplication").value(true))
                .andExpect(jsonPath("$.demoData").value(true))
                .andReturn();

        Matcher idMatcher = ID_FIELD_PATTERN.matcher(practiceRes.getResponse().getContentAsString());
        assertTrue(idMatcher.find());
        Long practiceAppId = Long.valueOf(idMatcher.group(1));

        // Duplicate practice application rejected
        mockMvc.perform(post("/api/applications/" + demoActiveJob.getId())
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isBadRequest());

        // Both applications appear in My Applications with distinct practice classification
        mockMvc.perform(get("/api/applications")
                        .header("Authorization", "Bearer " + studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].practiceApplication", containsInAnyOrder(false, true)));

        // Zero emails or SMS dispatched for practice application
        verifyNoInteractions(mailSender);
        verifyNoInteractions(smsService);

        // Genuine recruiter sees ONLY genuine application, other recruiter sees 0, and neither can mutate practice app
        mockMvc.perform(get("/api/recruiters/applications")
                        .header("Authorization", "Bearer " + recruiterJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].jobId").value(genuineActiveJob.getId()))
                .andExpect(jsonPath("$.content[0].practiceApplication").value(false));

        mockMvc.perform(get("/api/recruiters/applications")
                        .header("Authorization", "Bearer " + otherRecruiterJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(patch("/api/recruiters/applications/" + practiceAppId + "/status")
                        .header("Authorization", "Bearer " + recruiterJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SELECTED\"}"))
                .andExpect(status().isNotFound());

        // Student cannot access Admin practice simulation endpoint
        mockMvc.perform(patch("/api/admin/practice-applications/" + practiceAppId + "/status")
                        .header("Authorization", "Bearer " + studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SELECTED\"}"))
                .andExpect(status().isForbidden());

        // Admin CAN simulate practice status transition cleanly without touching genuine placement counts
        mockMvc.perform(patch("/api/admin/practice-applications/" + practiceAppId + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SELECTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SELECTED"))
                .andExpect(jsonPath("$.practiceApplication").value(true));

        // Verify unified Admin stats combine genuine + demo + practice once each without double-counting,
        // while keeping underlying practiceApplication flag and recruiter isolation intact
        long actualAppCount = applicationRepository.count();
        long actualSelectedCount = applicationRepository.findAll().stream()
                .filter(a -> "SELECTED".equalsIgnoreCase(a.getStatus()))
                .count();

        AdminDashboardStatsDTO stats = adminService.getDashboardStats();
        assertEquals(551L, stats.getTotalStudents());
        assertEquals(77L, stats.getTotalRecruiters());
        assertEquals(76L, stats.getTotalCompanies());
        assertEquals(181L, stats.getTotalJobs());
        assertEquals(151L, stats.getActiveJobs());
        assertEquals(20L, stats.getClosedJobs());
        assertEquals(10L, stats.getDraftJobs());
        assertEquals(actualAppCount, stats.getTotalApplications());
        assertEquals(1002L, stats.getTotalApplications());
        assertEquals(actualSelectedCount, stats.getSelectedPlacements());

        AdminReportDTO report = adminService.getReport();
        assertEquals(actualAppCount, report.getTotalApplications());
        assertEquals(actualSelectedCount, report.getSelectedPlacements());

        verifyNoInteractions(mailSender);
        verifyNoInteractions(smsService);
    }

    @Test
    @Transactional(readOnly = true)
    void seededDemoDataset_passesReadOnlyDataQualityAudit() {
        List<StudentProfile> demoProfiles = studentProfileRepository.findAll().stream()
                .filter(StudentProfile::isDemoData).toList();
        assertEquals(550, demoProfiles.size());
        for (StudentProfile sp : demoProfiles) {
            assertNotNull(sp.getUser());
            assertTrue(sp.getUser().isDemoData());
            assertFalse(sp.getSkills().isBlank());
            assertFalse(sp.getAddress().isBlank());
            assertFalse(sp.getGraduationYear().isBlank());
            assertFalse(sp.getCollegeName().isBlank());
            assertFalse(sp.getPreferredRole().isBlank());
            assertNull(sp.getPhone());
        }

        List<Company> demoCompanies = companyRepository.findAll().stream()
                .filter(Company::isDemoData).toList();
        assertEquals(75, demoCompanies.size());
        Set<String> companyNames = new HashSet<>();
        for (Company c : demoCompanies) {
            assertNotNull(c.getRecruiter());
            assertTrue(c.getRecruiter().isDemoData());
            assertTrue(companyNames.add(c.getName()));
            assertFalse(c.getLocation().isBlank());
            assertFalse(c.getIndustry().isBlank());
            assertFalse(c.getCompanySize().isBlank());
        }

        List<Job> demoJobs = jobRepository.findAll().stream()
                .filter(Job::isDemoData).toList();
        assertEquals(180, demoJobs.size());
        for (Job j : demoJobs) {
            assertNotNull(j.getCompany());
            assertNotNull(j.getRecruiter());
            assertFalse(j.getRequiredSkills().isBlank());
            assertFalse(j.getLocation().isBlank());
            assertNotNull(j.getSalaryMin());
            assertNotNull(j.getSalaryMax());
            assertTrue(j.getSalaryMax().compareTo(j.getSalaryMin()) >= 0);
            assertTrue(Set.of("ACTIVE", "CLOSED", "DRAFT").contains(j.getStatus()));
        }

        List<Application> demoApps = applicationRepository.findAll().stream()
                .filter(a -> a.isDemoData() && !a.isPracticeApplication()).toList();
        assertEquals(1000, demoApps.size());
        Set<String> pairs = new HashSet<>();
        for (Application a : demoApps) {
            assertNotNull(a.getStudent());
            assertNotNull(a.getJob());
            assertTrue(pairs.add(a.getStudent().getId() + ":" + a.getJob().getId()));
            assertTrue(Set.of("PENDING", "SHORTLISTED", "SELECTED", "REJECTED").contains(a.getStatus()));
        }
    }
}
