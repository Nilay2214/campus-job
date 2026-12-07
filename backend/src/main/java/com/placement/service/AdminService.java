package com.placement.service;

import com.placement.dto.AdminAnalyticsDTO;
import com.placement.dto.AdminApplicationDTO;
import com.placement.dto.AdminAuditLogDTO;
import com.placement.dto.AdminCompanyDTO;
import com.placement.dto.AdminCompanyDetailDTO;
import com.placement.dto.AdminDashboardStatsDTO;
import com.placement.dto.AdminJobDTO;
import com.placement.dto.AdminJobDetailDTO;
import com.placement.dto.AdminReportDTO;
import com.placement.dto.AdminUserDTO;
import com.placement.dto.AdminUserDetailDTO;
import com.placement.dto.ApplicationDTO;
import com.placement.entity.Application;
import com.placement.entity.Company;
import com.placement.entity.Job;
import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.exception.ResourceNotFoundException;
import com.placement.repository.ApplicationRepository;
import com.placement.repository.CompanyRepository;
import com.placement.repository.JobRepository;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Unified Admin aggregation, governance, and reporting service.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminService {

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CompanyRepository companyRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final MapperService mapperService;

    public AdminDashboardStatsDTO getDashboardStats() {
        List<User> users = dedupeById(userRepository.findAll(), User::getId);
        List<Company> companies = dedupeById(companyRepository.findAll(), Company::getId);
        List<Job> jobs = dedupeById(jobRepository.findAll(), Job::getId);
        List<Application> apps = dedupeById(applicationRepository.findAll(), Application::getId);

        long totalStudents = users.stream().filter(u -> u.getRole() == User.Role.STUDENT).count();
        long totalRecruiters = users.stream().filter(u -> u.getRole() == User.Role.RECRUITER).count();
        long totalAdmins = users.stream().filter(u -> u.getRole() == User.Role.ADMIN).count();

        long activeJobs = jobs.stream().filter(j -> "ACTIVE".equalsIgnoreCase(j.getStatus())).count();
        long closedJobs = jobs.stream().filter(j -> "CLOSED".equalsIgnoreCase(j.getStatus())).count();
        long draftJobs = jobs.stream().filter(j -> "DRAFT".equalsIgnoreCase(j.getStatus())).count();

        long pendingApplications = apps.stream().filter(a -> "PENDING".equalsIgnoreCase(a.getStatus())).count();
        long shortlistedApplications = apps.stream().filter(a -> "SHORTLISTED".equalsIgnoreCase(a.getStatus())).count();
        long rejectedApplications = apps.stream().filter(a -> "REJECTED".equalsIgnoreCase(a.getStatus())).count();
        long selectedPlacements = apps.stream().filter(a -> "SELECTED".equalsIgnoreCase(a.getStatus())).count();

        return AdminDashboardStatsDTO.builder()
                .totalStudents(totalStudents)
                .totalRecruiters(totalRecruiters)
                .totalAdmins(totalAdmins)
                .totalCompanies(companies.size())
                .totalJobs(jobs.size())
                .activeJobs(activeJobs)
                .closedJobs(closedJobs)
                .draftJobs(draftJobs)
                .totalApplications(apps.size())
                .pendingApplications(pendingApplications)
                .shortlistedApplications(shortlistedApplications)
                .rejectedApplications(rejectedApplications)
                .selectedPlacements(selectedPlacements)
                .build();
    }

    public List<AdminUserDTO> listUsers() {
        return dedupeById(userRepository.findAll(), User::getId).stream()
                .map(this::toAdminUserDTO)
                .collect(Collectors.toList());
    }

    public List<AdminUserDTO> listUsersFiltered(String role, String status, String search) {
        String normalizedRole = normalizeUpper(role);
        String normalizedStatus = normalizeUpper(status);
        String q = normalizeLower(search);

        return listUsers().stream()
                .filter(u -> normalizedRole.isEmpty() || normalizedRole.equalsIgnoreCase(u.getRole()))
                .filter(u -> {
                    if (normalizedStatus.isEmpty()) return true;
                    if ("ACTIVE".equals(normalizedStatus)) return u.isEnabled();
                    if ("DISABLED".equals(normalizedStatus)) return !u.isEnabled();
                    return true;
                })
                .filter(u -> q.isEmpty()
                        || containsIgnoreCase(u.getEmail(), q)
                        || containsIgnoreCase(u.getFullName(), q)
                        || String.valueOf(u.getId()).contains(q))
                .sorted(Comparator.comparing(AdminUserDTO::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public AdminUserDetailDTO getUserDetail(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        AdminUserDetailDTO.AdminUserDetailDTOBuilder builder = AdminUserDetailDTO.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .role(user.getRole() != null ? user.getRole().name() : null)
                .enabled(user.isEnabled())
                .emailVerified(Boolean.TRUE.equals(user.getEmailVerified()))
                .phoneVerified(user.isPhoneVerified())
                .demoData(user.isDemoData())
                .createdAt(user.getCreatedAt())
                .applications(Collections.emptyList())
                .companies(Collections.emptyList())
                .jobs(Collections.emptyList());

        if (user.getRole() == User.Role.STUDENT) {
            StudentProfile sp = studentProfileRepository != null
                    ? studentProfileRepository.findWithUserByUserId(userId).orElse(null)
                    : null;
            List<AdminApplicationDTO> studentApps = dedupeById(
                    applicationRepository.findWithDetailsByStudentUserId(userId), Application::getId).stream()
                    .map(this::toAdminApplicationDTO)
                    .collect(Collectors.toList());
            if (sp != null) {
                builder.studentProfile(AdminUserDetailDTO.StudentSummary.builder()
                        .profileId(sp.getId())
                        .department(sp.getDepartment())
                        .branch(sp.getBranch())
                        .cgpa(sp.getCgpa())
                        .graduationYear(sp.getGraduationYear())
                        .collegeName(sp.getCollegeName())
                        .preferredRole(sp.getPreferredRole())
                        .skills(sp.getSkills())
                        .address(sp.getAddress())
                        .hasResume(sp.getResumeUrl() != null && !sp.getResumeUrl().isBlank())
                        .applicationCount(studentApps.size())
                        .build());
            }
            builder.applications(studentApps);
        } else if (user.getRole() == User.Role.RECRUITER) {
            Map<Long, Long> jobCountByCompany = countJobsPerCompanyMap();
            Map<Long, Long> appCountByJob = countApplicationsPerJobMap();

            List<AdminCompanyDTO> recruiterCompanies = dedupeById(
                    companyRepository.findByRecruiter(user), Company::getId).stream()
                    .map(c -> toAdminCompanyDTO(c, jobCountByCompany.getOrDefault(c.getId(), 0L)))
                    .collect(Collectors.toList());

            List<AdminJobDTO> recruiterJobs = dedupeById(
                    jobRepository.findByRecruiter_Id(userId), Job::getId).stream()
                    .map(j -> toAdminJobDTO(j, appCountByJob.getOrDefault(j.getId(), 0L)))
                    .sorted(Comparator.comparing(AdminJobDTO::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                            .thenComparing(AdminJobDTO::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                    .collect(Collectors.toList());

            builder.companies(recruiterCompanies);
            builder.jobs(recruiterJobs);
        }

        return builder.build();
    }

    /**
     * Enable or disable a user account. ADMIN-only (enforced at the controller).
     *
     * <p>Safety rules:
     * <ul>
     *   <li>Synthetic non-authentication accounts ({@code demoData = true}) can never be enabled.</li>
     *   <li>Only the {@code enabled} flag is modified — role is never changed here.</li>
     *   <li>Never allow disabling the last enabled ADMIN account.</li>
     * </ul>
     */
    @Transactional
    public AdminUserDTO updateUserStatus(Long userId, boolean enabled) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        if (user.isDemoData()) {
            throw new IllegalStateException("Protected non-authentication account cannot be modified");
        }

        if (!enabled && user.getRole() == User.Role.ADMIN) {
            long enabledAdminCount = dedupeById(userRepository.findAll(), User::getId).stream()
                    .filter(u -> u.getRole() == User.Role.ADMIN && u.isEnabled())
                    .count();
            if (enabledAdminCount <= 1) {
                throw new IllegalStateException("Cannot disable the last enabled ADMIN account");
            }
        }

        user.setEnabled(enabled);
        user.incrementTokenVersion();
        user = userRepository.save(user);
        return toAdminUserDTO(user);
    }

    public List<AdminCompanyDTO> listCompanies() {
        Map<Long, Long> jobCountByCompany = countJobsPerCompanyMap();
        List<Company> companies = companyRepository.findAllWithRecruiter();
        if (companies == null || companies.isEmpty()) {
            companies = companyRepository.findAll();
        }
        return dedupeById(companies, Company::getId).stream()
                .map(c -> toAdminCompanyDTO(c, jobCountByCompany.getOrDefault(c.getId(), 0L)))
                .collect(Collectors.toList());
    }

    public List<AdminCompanyDTO> listCompaniesFiltered(String search) {
        String q = normalizeLower(search);
        return listCompanies().stream()
                .filter(c -> q.isEmpty()
                        || containsIgnoreCase(c.getName(), q)
                        || containsIgnoreCase(c.getIndustry(), q)
                        || containsIgnoreCase(c.getLocation(), q)
                        || containsIgnoreCase(c.getRecruiterEmail(), q))
                .sorted(Comparator.comparing(AdminCompanyDTO::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(AdminCompanyDTO::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public AdminCompanyDetailDTO getCompanyDetail(Long companyId) {
        Company company = companyRepository.findWithRecruiterById(companyId)
                .or(() -> companyRepository.findById(companyId))
                .orElseThrow(() -> new ResourceNotFoundException("Company not found with id: " + companyId));

        Map<Long, Long> appCountByJob = countApplicationsPerJobMap();
        List<AdminJobDTO> jobs = dedupeById(
                jobRepository.findByCompanyIdWithRelations(companyId), Job::getId).stream()
                .map(j -> toAdminJobDTO(j, appCountByJob.getOrDefault(j.getId(), 0L)))
                .collect(Collectors.toList());
        long totalApplications = jobs.stream().mapToLong(AdminJobDTO::getApplicationCount).sum();

        return AdminCompanyDetailDTO.builder()
                .id(company.getId())
                .name(company.getName())
                .industry(company.getIndustry())
                .location(company.getLocation())
                .website(company.getWebsite())
                .description(company.getDescription())
                .logo(company.getLogo())
                .companySize(company.getCompanySize())
                .createdAt(company.getCreatedAt())
                .recruiterId(company.getRecruiter() != null ? company.getRecruiter().getId() : null)
                .recruiterName(company.getRecruiter() != null ? company.getRecruiter().getFullName() : null)
                .recruiterEmail(company.getRecruiter() != null ? company.getRecruiter().getEmail() : null)
                .totalJobs(jobs.size())
                .totalApplications(totalApplications)
                .jobs(jobs)
                .build();
    }

    public Page<AdminJobDTO> listJobs(
            String status,
            String employmentType,
            Long companyId,
            String search,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        validatePagination(page, size);
        List<AdminJobDTO> filtered = findAllMatchingJobs(status, employmentType, companyId, search, sortBy, sortDir);
        return paginateList(filtered, page, size);
    }

    public List<AdminJobDTO> findAllMatchingJobs(
            String status,
            String employmentType,
            Long companyId,
            String search,
            String sortBy,
            String sortDir) {
        Map<Long, Long> appCountByJob = countApplicationsPerJobMap();
        List<Job> rawJobs = jobRepository.findAllWithRelations();
        if (rawJobs == null || rawJobs.isEmpty()) {
            rawJobs = jobRepository.findAll();
        }
        String normStatus = normalizeUpper(status);
        String normType = normalizeEnumToken(employmentType);
        String q = normalizeLower(search);
        boolean asc = "asc".equalsIgnoreCase(sortDir);
        String sortField = normalizeLower(sortBy);

        Comparator<AdminJobDTO> comparator = switch (sortField) {
            case "title" -> Comparator.comparing(j -> normalizeLower(j.getTitle()));
            case "applications", "applicationcount" -> Comparator.comparingLong(AdminJobDTO::getApplicationCount);
            case "deadline" -> Comparator.comparing(AdminJobDTO::getDeadline, Comparator.nullsLast(Comparator.naturalOrder()));
            case "salarymax" -> Comparator.comparing(AdminJobDTO::getSalaryMax, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> Comparator.comparing(AdminJobDTO::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        };
        if (!asc) {
            comparator = comparator.reversed();
        }
        comparator = comparator.thenComparing(AdminJobDTO::getId, Comparator.nullsLast(Comparator.reverseOrder()));

        return dedupeById(rawJobs, Job::getId).stream()
                .filter(j -> normStatus.isEmpty() || normStatus.equalsIgnoreCase(j.getStatus()))
                .filter(j -> normType.isEmpty() || normType.equals(normalizeEnumToken(j.getEmploymentType())))
                .filter(j -> companyId == null || (j.getCompany() != null && companyId.equals(j.getCompany().getId())))
                .filter(j -> q.isEmpty()
                        || containsIgnoreCase(j.getTitle(), q)
                        || containsIgnoreCase(j.getLocation(), q)
                        || containsIgnoreCase(j.getRequiredSkills(), q)
                        || (j.getCompany() != null && containsIgnoreCase(j.getCompany().getName(), q))
                        || (j.getRecruiter() != null && containsIgnoreCase(j.getRecruiter().getEmail(), q))
                        || String.valueOf(j.getId()).contains(q))
                .map(j -> toAdminJobDTO(j, appCountByJob.getOrDefault(j.getId(), 0L)))
                .sorted(comparator)
                .collect(Collectors.toList());
    }

    public AdminJobDetailDTO getJobDetail(Long jobId) {
        Job job = jobRepository.findWithRelationsById(jobId)
                .or(() -> jobRepository.findById(jobId))
                .orElseThrow(() -> new ResourceNotFoundException("Job not found with id: " + jobId));

        List<AdminApplicationDTO> applications = dedupeById(
                applicationRepository.findWithDetailsByJobId(jobId), Application::getId).stream()
                .map(this::toAdminApplicationDTO)
                .collect(Collectors.toList());

        return AdminJobDetailDTO.builder()
                .id(job.getId())
                .title(job.getTitle())
                .description(job.getDescription())
                .eligibility(job.getEligibility())
                .requiredSkills(job.getRequiredSkills())
                .location(job.getLocation())
                .employmentType(job.getEmploymentType())
                .workMode(job.getWorkMode())
                .experience(job.getExperience())
                .salaryMin(job.getSalaryMin())
                .salaryMax(job.getSalaryMax())
                .deadline(job.getDeadline())
                .status(job.getStatus())
                .createdAt(job.getCreatedAt())
                .companyId(job.getCompany() != null ? job.getCompany().getId() : null)
                .companyName(job.getCompany() != null ? job.getCompany().getName() : null)
                .companyLocation(job.getCompany() != null ? job.getCompany().getLocation() : null)
                .recruiterId(job.getRecruiter() != null ? job.getRecruiter().getId() : null)
                .recruiterName(job.getRecruiter() != null ? job.getRecruiter().getFullName() : null)
                .recruiterEmail(job.getRecruiter() != null ? job.getRecruiter().getEmail() : null)
                .applicationCount(applications.size())
                .applications(applications)
                .build();
    }

    public Page<AdminApplicationDTO> listApplications(
            String status,
            Long jobId,
            Long companyId,
            Long studentUserId,
            String month,
            String search,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        validatePagination(page, size);
        List<AdminApplicationDTO> filtered = findAllMatchingApplications(
                status, jobId, companyId, studentUserId, month, search, sortBy, sortDir);
        return paginateList(filtered, page, size);
    }

    public List<AdminApplicationDTO> findAllMatchingApplications(
            String status,
            Long jobId,
            Long companyId,
            Long studentUserId,
            String month,
            String search,
            String sortBy,
            String sortDir) {
        List<Application> rawApps = applicationRepository.findAllWithDetails();
        if (rawApps == null || rawApps.isEmpty()) {
            rawApps = applicationRepository.findAll();
        }
        String normStatus = normalizeUpper(status);
        String normMonth = month == null ? "" : month.trim();
        String q = normalizeLower(search);
        boolean asc = "asc".equalsIgnoreCase(sortDir);
        String sortField = normalizeLower(sortBy);

        Comparator<AdminApplicationDTO> comparator = switch (sortField) {
            case "status" -> Comparator.comparing(a -> normalizeLower(a.getStatus()));
            case "studentname" -> Comparator.comparing(a -> normalizeLower(a.getStudentName()));
            case "jobtitle" -> Comparator.comparing(a -> normalizeLower(a.getJobTitle()));
            default -> Comparator.comparing(AdminApplicationDTO::getAppliedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        };
        if (!asc) {
            comparator = comparator.reversed();
        }
        comparator = comparator.thenComparing(AdminApplicationDTO::getId, Comparator.nullsLast(Comparator.reverseOrder()));

        return dedupeById(rawApps, Application::getId).stream()
                .filter(a -> normStatus.isEmpty() || normStatus.equalsIgnoreCase(a.getStatus()))
                .filter(a -> jobId == null || (a.getJob() != null && jobId.equals(a.getJob().getId())))
                .filter(a -> companyId == null || (a.getJob() != null && companyId(a.getJob()) != null
                        && companyId.equals(companyId(a.getJob()))))
                .filter(a -> studentUserId == null || (a.getStudent() != null && a.getStudent().getUser() != null
                        && studentUserId.equals(a.getStudent().getUser().getId())))
                .filter(a -> {
                    if (normMonth.isEmpty()) return true;
                    if (a.getAppliedAt() == null) return false;
                    return YearMonth.from(a.getAppliedAt()).toString().equals(normMonth);
                })
                .filter(a -> {
                    if (q.isEmpty()) return true;
                    String sName = a.getStudent() != null ? a.getStudent().getFullName() : null;
                    String sEmail = a.getStudent() != null && a.getStudent().getUser() != null
                            ? a.getStudent().getUser().getEmail() : null;
                    String jTitle = a.getJob() != null ? a.getJob().getTitle() : null;
                    String cName = a.getJob() != null && a.getJob().getCompany() != null
                            ? a.getJob().getCompany().getName() : null;
                    return containsIgnoreCase(sName, q)
                            || containsIgnoreCase(sEmail, q)
                            || containsIgnoreCase(jTitle, q)
                            || containsIgnoreCase(cName, q)
                            || String.valueOf(a.getId()).contains(q);
                })
                .map(this::toAdminApplicationDTO)
                .sorted(comparator)
                .collect(Collectors.toList());
    }

    public AdminApplicationDTO getApplicationDetail(Long applicationId) {
        Application application = applicationRepository.findWithDetailsById(applicationId)
                .or(() -> applicationRepository.findById(applicationId))
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));
        return toAdminApplicationDTO(application);
    }

    public AdminAnalyticsDTO getAnalytics() {
        return getAnalytics(true);
    }

    /**
     * Unified platform analytics across all genuine and seeded records.
     */
    public AdminAnalyticsDTO getAnalytics(boolean unusedIncludeDemo) {
        List<Application> apps = dedupeById(applicationRepository.findAllWithDetails(), Application::getId);
        if (apps.isEmpty()) {
            apps = dedupeById(applicationRepository.findAll(), Application::getId);
        }
        List<Job> jobs = dedupeById(jobRepository.findAllWithRelations(), Job::getId);
        if (jobs.isEmpty()) {
            jobs = dedupeById(jobRepository.findAll(), Job::getId);
        }
        List<User> users = dedupeById(userRepository.findAll(), User::getId);
        List<Company> companies = dedupeById(companyRepository.findAll(), Company::getId);

        Map<String, Long> byStatus = new LinkedHashMap<>();
        if (!apps.isEmpty()) {
            byStatus.put("PENDING", 0L);
            byStatus.put("SHORTLISTED", 0L);
            byStatus.put("SELECTED", 0L);
            byStatus.put("REJECTED", 0L);
            for (Application a : apps) {
                String key = a.getStatus() == null ? "UNKNOWN" : a.getStatus().toUpperCase(Locale.ROOT);
                byStatus.merge(key, 1L, Long::sum);
            }
        }

        List<AdminAnalyticsDTO.MonthlyCount> appsByMonth = monthlyCounts(
                apps.stream().map(Application::getAppliedAt).collect(Collectors.toList()));
        List<AdminAnalyticsDTO.MonthlyCount> placementsByMonth = monthlyCounts(
                apps.stream()
                        .filter(a -> "SELECTED".equalsIgnoreCase(a.getStatus()))
                        .map(Application::getAppliedAt)
                        .collect(Collectors.toList()));
        List<AdminAnalyticsDTO.MonthlyCount> userGrowth = monthlyCounts(
                users.stream().map(User::getCreatedAt).collect(Collectors.toList()));

        Map<Long, Long> jobCountByCompany = jobs.stream()
                .map(this::companyId)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        Map<Long, Long> appCountByCompany = apps.stream()
                .map(Application::getJob)
                .filter(Objects::nonNull)
                .map(this::companyId)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));

        List<AdminAnalyticsDTO.CompanyJobs> topCompanies = companies.stream()
                .map(c -> AdminAnalyticsDTO.CompanyJobs.builder()
                        .companyId(c.getId())
                        .companyName(c.getName())
                        .jobCount(jobCountByCompany.getOrDefault(c.getId(), 0L))
                        .applicationCount(appCountByCompany.getOrDefault(c.getId(), 0L))
                        .build())
                .sorted(Comparator.comparingLong(AdminAnalyticsDTO.CompanyJobs::getApplicationCount).reversed()
                        .thenComparing(Comparator.comparingLong(AdminAnalyticsDTO.CompanyJobs::getJobCount).reversed())
                        .thenComparing(c -> normalizeLower(c.getCompanyName())))
                .limit(10)
                .collect(Collectors.toList());

        Map<String, Long> jobsByType = jobs.stream()
                .collect(Collectors.groupingBy(
                        j -> j.getEmploymentType() == null ? "UNKNOWN" : j.getEmploymentType().toUpperCase(Locale.ROOT),
                        LinkedHashMap::new,
                        Collectors.counting()));

        return AdminAnalyticsDTO.builder()
                .applicationsByStatus(byStatus)
                .applicationsByMonth(appsByMonth)
                .placementsByMonth(placementsByMonth)
                .userGrowth(userGrowth)
                .topCompanies(topCompanies)
                .jobsByType(jobsByType)
                .build();
    }

    public AdminReportDTO getReport() {
        return getReport(true);
    }

    /**
     * Unified platform report across all genuine and seeded records.
     */
    public AdminReportDTO getReport(boolean unusedIncludeDemo) {
        List<User> users = dedupeById(userRepository.findAll(), User::getId);
        List<Job> jobs = dedupeById(jobRepository.findAllWithRelations(), Job::getId);
        if (jobs.isEmpty()) {
            jobs = dedupeById(jobRepository.findAll(), Job::getId);
        }
        List<Application> apps = dedupeById(applicationRepository.findAll(), Application::getId);
        List<Company> companies = dedupeById(companyRepository.findAll(), Company::getId);

        Map<Long, Long> appCountByJob = apps.stream()
                .filter(a -> a.getJob() != null && a.getJob().getId() != null)
                .collect(Collectors.groupingBy(a -> a.getJob().getId(), Collectors.counting()));

        Map<Long, Long> jobCountByCompany = jobs.stream()
                .map(this::companyId)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));

        List<AdminReportDTO.JobRow> topJobs = jobs.stream()
                .map(j -> AdminReportDTO.JobRow.builder()
                        .jobId(j.getId())
                        .title(j.getTitle())
                        .companyName(j.getCompany() != null ? j.getCompany().getName() : null)
                        .applicationCount(appCountByJob.getOrDefault(j.getId(), 0L))
                        .status(j.getStatus())
                        .build())
                .sorted(Comparator.comparingLong(AdminReportDTO.JobRow::getApplicationCount).reversed()
                        .thenComparing(AdminReportDTO.JobRow::getJobId, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(10)
                .collect(Collectors.toList());

        List<AdminReportDTO.CompanyRow> companiesByJobs = companies.stream()
                .map(c -> AdminReportDTO.CompanyRow.builder()
                        .companyId(c.getId())
                        .companyName(c.getName())
                        .jobCount(jobCountByCompany.getOrDefault(c.getId(), 0L))
                        .build())
                .sorted(Comparator.comparingLong(AdminReportDTO.CompanyRow::getJobCount).reversed()
                        .thenComparing(c -> normalizeLower(c.getCompanyName())))
                .limit(10)
                .collect(Collectors.toList());

        return AdminReportDTO.builder()
                .totalStudents(users.stream().filter(u -> u.getRole() == User.Role.STUDENT).count())
                .totalRecruiters(users.stream().filter(u -> u.getRole() == User.Role.RECRUITER).count())
                .totalCompanies(companies.size())
                .totalJobs(jobs.size())
                .activeJobs(jobs.stream().filter(j -> "ACTIVE".equalsIgnoreCase(j.getStatus())).count())
                .closedJobs(jobs.stream().filter(j -> "CLOSED".equalsIgnoreCase(j.getStatus())).count())
                .draftJobs(jobs.stream().filter(j -> "DRAFT".equalsIgnoreCase(j.getStatus())).count())
                .totalApplications(apps.size())
                .pendingApplications(apps.stream().filter(a -> "PENDING".equalsIgnoreCase(a.getStatus())).count())
                .shortlistedApplications(apps.stream().filter(a -> "SHORTLISTED".equalsIgnoreCase(a.getStatus())).count())
                .selectedPlacements(apps.stream().filter(a -> "SELECTED".equalsIgnoreCase(a.getStatus())).count())
                .rejectedApplications(apps.stream().filter(a -> "REJECTED".equalsIgnoreCase(a.getStatus())).count())
                .topJobsByApplications(topJobs)
                .companiesByJobs(companiesByJobs)
                .build();
    }

    public String exportReportCsv() {
        AdminReportDTO report = getReport();
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb, "Section", "Metric / Name", "Secondary Info", "Value");
        appendCsvRow(sb, "Summary", "Total Students", "", report.getTotalStudents());
        appendCsvRow(sb, "Summary", "Total Recruiters", "", report.getTotalRecruiters());
        appendCsvRow(sb, "Summary", "Total Companies", "", report.getTotalCompanies());
        appendCsvRow(sb, "Summary", "Total Jobs", "", report.getTotalJobs());
        appendCsvRow(sb, "Summary", "Active Jobs", "", report.getActiveJobs());
        appendCsvRow(sb, "Summary", "Closed Jobs", "", report.getClosedJobs());
        appendCsvRow(sb, "Summary", "Draft Jobs", "", report.getDraftJobs());
        appendCsvRow(sb, "Summary", "Total Applications", "", report.getTotalApplications());
        appendCsvRow(sb, "Summary", "Pending Applications", "", report.getPendingApplications());
        appendCsvRow(sb, "Summary", "Shortlisted Applications", "", report.getShortlistedApplications());
        appendCsvRow(sb, "Summary", "Selected Placements", "", report.getSelectedPlacements());
        appendCsvRow(sb, "Summary", "Rejected Applications", "", report.getRejectedApplications());

        for (AdminReportDTO.JobRow job : report.getTopJobsByApplications()) {
            appendCsvRow(sb, "Top Job", safeStr(job.getTitle()),
                    safeStr(job.getCompanyName()) + " (" + safeStr(job.getStatus()) + ")",
                    job.getApplicationCount());
        }
        for (AdminReportDTO.CompanyRow company : report.getCompaniesByJobs()) {
            appendCsvRow(sb, "Company Jobs", safeStr(company.getCompanyName()), "", company.getJobCount());
        }
        return sb.toString();
    }

    public String exportUsersCsv(String role, String status, String search) {
        List<AdminUserDTO> rows = listUsersFiltered(role, status, search);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb, "User ID", "Full Name", "Email", "Role", "Status", "Created At");
        for (AdminUserDTO u : rows) {
            appendCsvRow(sb,
                    u.getId(),
                    safeStr(u.getFullName()),
                    safeStr(u.getEmail()),
                    safeStr(u.getRole()),
                    u.isEnabled() ? "ACTIVE" : "DISABLED",
                    u.getCreatedAt() != null ? u.getCreatedAt().toString() : "");
        }
        return sb.toString();
    }

    public String exportCompaniesCsv(String search) {
        List<AdminCompanyDTO> rows = listCompaniesFiltered(search);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb, "Company ID", "Name", "Industry", "Location", "Company Size", "Website",
                "Recruiter Email", "Job Count", "Created At");
        for (AdminCompanyDTO c : rows) {
            appendCsvRow(sb,
                    c.getId(),
                    safeStr(c.getName()),
                    safeStr(c.getIndustry()),
                    safeStr(c.getLocation()),
                    safeStr(c.getCompanySize()),
                    safeStr(c.getWebsite()),
                    safeStr(c.getRecruiterEmail()),
                    c.getJobCount(),
                    c.getCreatedAt() != null ? c.getCreatedAt().toString() : "");
        }
        return sb.toString();
    }

    public String exportJobsCsv(String status, String employmentType, Long companyId, String search,
                                String sortBy, String sortDir) {
        List<AdminJobDTO> rows = findAllMatchingJobs(status, employmentType, companyId, search, sortBy, sortDir);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb, "Job ID", "Title", "Company", "Location", "Employment Type", "Work Mode",
                "Status", "Applications", "Deadline", "Created At");
        for (AdminJobDTO j : rows) {
            appendCsvRow(sb,
                    j.getId(),
                    safeStr(j.getTitle()),
                    safeStr(j.getCompanyName()),
                    safeStr(j.getLocation()),
                    safeStr(j.getEmploymentType()),
                    safeStr(j.getWorkMode()),
                    safeStr(j.getStatus()),
                    j.getApplicationCount(),
                    j.getDeadline() != null ? j.getDeadline().toString() : "",
                    j.getCreatedAt() != null ? j.getCreatedAt().toString() : "");
        }
        return sb.toString();
    }

    public String exportApplicationsCsv(String status, Long jobId, Long companyId, Long studentUserId,
                                        String month, String search, String sortBy, String sortDir) {
        List<AdminApplicationDTO> rows = findAllMatchingApplications(
                status, jobId, companyId, studentUserId, month, search, sortBy, sortDir);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb, "Application ID", "Student Name", "Student Email", "Branch", "CGPA",
                "Job Title", "Company", "Status", "Applied At");
        for (AdminApplicationDTO a : rows) {
            appendCsvRow(sb,
                    a.getId(),
                    safeStr(a.getStudentName()),
                    safeStr(a.getStudentEmail()),
                    safeStr(a.getBranch()),
                    safeStr(a.getCgpa()),
                    safeStr(a.getJobTitle()),
                    safeStr(a.getCompanyName()),
                    safeStr(a.getStatus()),
                    a.getAppliedAt() != null ? a.getAppliedAt().toString() : "");
        }
        return sb.toString();
    }

    public List<AdminAuditLogDTO> getAuditLogs() {
        List<AdminAuditLogDTO> logs = new ArrayList<>();

        dedupeById(userRepository.findAll(), User::getId).forEach(u -> logs.add(AdminAuditLogDTO.builder()
                .timestamp(u.getCreatedAt() != null ? u.getCreatedAt() : LocalDateTime.now())
                .action("REGISTER")
                .actor(u.getEmail())
                .subject("User #" + u.getId())
                .details("Role: " + u.getRole())
                .demoData(false)
                .build()));

        dedupeById(companyRepository.findAllWithRecruiter(), Company::getId).forEach(c -> logs.add(AdminAuditLogDTO.builder()
                .timestamp(c.getCreatedAt() != null ? c.getCreatedAt() : LocalDateTime.now())
                .action("CREATE_COMPANY")
                .actor(c.getRecruiter() != null ? c.getRecruiter().getEmail() : "system")
                .subject("Company: " + c.getName())
                .details("Industry: " + safeStr(c.getIndustry()))
                .demoData(false)
                .build()));

        dedupeById(jobRepository.findAllWithRelations(), Job::getId).forEach(j -> logs.add(AdminAuditLogDTO.builder()
                .timestamp(j.getCreatedAt() != null ? j.getCreatedAt() : LocalDateTime.now())
                .action("POST_JOB")
                .actor(j.getRecruiter() != null ? j.getRecruiter().getEmail() : "system")
                .subject("Job: " + j.getTitle())
                .details("Status: " + j.getStatus())
                .demoData(false)
                .build()));

        dedupeById(applicationRepository.findAllWithDetails(), Application::getId).forEach(a -> logs.add(AdminAuditLogDTO.builder()
                .timestamp(a.getAppliedAt() != null ? a.getAppliedAt() : LocalDateTime.now())
                .action("APPLY_JOB")
                .actor(a.getStudent() != null && a.getStudent().getUser() != null
                        ? a.getStudent().getUser().getEmail() : "student")
                .subject("Application #" + a.getId())
                .details("Status: " + a.getStatus())
                .demoData(false)
                .build()));

        logs.sort(Comparator.comparing(AdminAuditLogDTO::getTimestamp,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return logs;
    }

    /**
     * Admin-controlled simulation transition strictly scoped to practice applications.
     * Never alters genuine hiring records and never emits email/SMS notifications.
     */
    @Transactional
    public ApplicationDTO updatePracticeApplicationStatus(Long applicationId, String rawStatus) {
        String newStatus = rawStatus == null ? "" : rawStatus.trim().toUpperCase(Locale.ROOT);
        if (!newStatus.equals("PENDING") && !newStatus.equals("SHORTLISTED")
                && !newStatus.equals("SELECTED") && !newStatus.equals("REJECTED")) {
            throw new IllegalArgumentException("Invalid application status: " + newStatus);
        }
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));
        if (!application.isPracticeApplication()) {
            throw new IllegalStateException("Simulated status updates apply only to practice applications.");
        }
        application.setStatus(newStatus);
        Application saved = applicationRepository.save(application);
        return mapperService != null
                ? mapperService.applicationToDTO(saved)
                : ApplicationDTO.builder()
                        .id(saved.getId())
                        .status(saved.getStatus())
                        .demoData(saved.isDemoData())
                        .practiceApplication(saved.isPracticeApplication())
                        .appliedAt(saved.getAppliedAt())
                        .build();
    }

    private AdminUserDTO toAdminUserDTO(User u) {
        return AdminUserDTO.builder()
                .id(u.getId())
                .fullName(u.getFullName())
                .email(u.getEmail())
                .role(u.getRole() != null ? u.getRole().name() : null)
                .enabled(u.isEnabled())
                .demoData(u.isDemoData())
                .demoBatchId(u.getDemoBatchId())
                .createdAt(u.getCreatedAt())
                .build();
    }

    private AdminCompanyDTO toAdminCompanyDTO(Company c, long jobCount) {
        return AdminCompanyDTO.builder()
                .id(c.getId())
                .name(c.getName())
                .industry(c.getIndustry())
                .location(c.getLocation())
                .website(c.getWebsite())
                .description(c.getDescription())
                .logo(c.getLogo())
                .createdAt(c.getCreatedAt())
                .recruiterEmail(c.getRecruiter() != null ? c.getRecruiter().getEmail() : null)
                .companySize(c.getCompanySize())
                .demoData(c.isDemoData())
                .demoBatchId(c.getDemoBatchId())
                .jobCount(jobCount)
                .build();
    }

    private AdminJobDTO toAdminJobDTO(Job j, long applicationCount) {
        return AdminJobDTO.builder()
                .id(j.getId())
                .title(j.getTitle())
                .location(j.getLocation())
                .employmentType(j.getEmploymentType())
                .workMode(j.getWorkMode())
                .salaryMin(j.getSalaryMin())
                .salaryMax(j.getSalaryMax())
                .deadline(j.getDeadline())
                .status(j.getStatus())
                .createdAt(j.getCreatedAt())
                .companyId(j.getCompany() != null ? j.getCompany().getId() : null)
                .companyName(j.getCompany() != null ? j.getCompany().getName() : null)
                .recruiterId(j.getRecruiter() != null ? j.getRecruiter().getId() : null)
                .recruiterEmail(j.getRecruiter() != null ? j.getRecruiter().getEmail() : null)
                .applicationCount(applicationCount)
                .build();
    }

    private AdminApplicationDTO toAdminApplicationDTO(Application a) {
        StudentProfile s = a.getStudent();
        User u = s != null ? s.getUser() : null;
        Job j = a.getJob();
        Company c = j != null ? j.getCompany() : null;
        return AdminApplicationDTO.builder()
                .id(a.getId())
                .status(a.getStatus())
                .appliedAt(a.getAppliedAt())
                .studentId(s != null ? s.getId() : null)
                .studentUserId(u != null ? u.getId() : null)
                .studentName(s != null && s.getFullName() != null ? s.getFullName() : (u != null ? u.getFullName() : null))
                .studentEmail(u != null ? u.getEmail() : null)
                .branch(s != null ? s.getBranch() : null)
                .cgpa(s != null ? s.getCgpa() : null)
                .hasResume(s != null && s.getResumeUrl() != null && !s.getResumeUrl().isBlank())
                .jobId(j != null ? j.getId() : null)
                .jobTitle(j != null ? j.getTitle() : null)
                .jobStatus(j != null ? j.getStatus() : null)
                .companyId(c != null ? c.getId() : null)
                .companyName(c != null ? c.getName() : null)
                .practiceApplication(a.isPracticeApplication())
                .build();
    }

    private Map<Long, Long> countJobsPerCompanyMap() {
        List<Object[]> rows = companyRepository.countJobsPerCompany();
        if (rows == null) return new HashMap<>();
        return rows.stream()
                .filter(row -> row != null && row.length >= 2 && row[0] != null && row[1] != null)
                .collect(Collectors.toMap(
                        row -> ((Number) row[0]).longValue(),
                        row -> ((Number) row[1]).longValue(),
                        Long::sum));
    }

    private Map<Long, Long> countApplicationsPerJobMap() {
        List<Object[]> rows = applicationRepository.countApplicationsPerJob();
        if (rows == null) return new HashMap<>();
        return rows.stream()
                .filter(row -> row != null && row.length >= 2 && row[0] != null && row[1] != null)
                .collect(Collectors.toMap(
                        row -> ((Number) row[0]).longValue(),
                        row -> ((Number) row[1]).longValue(),
                        Long::sum));
    }

    private static <T> List<T> dedupeById(List<T> items, Function<T, Long> idExtractor) {
        if (items == null || items.isEmpty()) return Collections.emptyList();
        Map<Long, T> byId = new LinkedHashMap<>();
        List<T> withoutId = new ArrayList<>();
        for (T item : items) {
            if (item == null) continue;
            Long id = idExtractor.apply(item);
            if (id == null) {
                withoutId.add(item);
            } else {
                byId.putIfAbsent(id, item);
            }
        }
        if (withoutId.isEmpty()) {
            return new ArrayList<>(byId.values());
        }
        List<T> combined = new ArrayList<>(byId.values());
        combined.addAll(withoutId);
        return combined;
    }

    private static <T> Page<T> paginateList(List<T> list, int page, int size) {
        int total = list.size();
        int fromIndex = Math.min(page * size, total);
        int toIndex = Math.min(fromIndex + size, total);
        return new PageImpl<>(list.subList(fromIndex, toIndex), PageRequest.of(page, size), total);
    }

    private static void validatePagination(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("pageNumber must be >= 0");
        }
        if (size <= 0 || size > 200) {
            throw new IllegalArgumentException("pageSize must be between 1 and 200");
        }
    }

    private Long companyId(Job j) {
        return j != null && j.getCompany() != null ? j.getCompany().getId() : null;
    }

    private List<AdminAnalyticsDTO.MonthlyCount> monthlyCounts(List<LocalDateTime> timestamps) {
        return timestamps.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        YearMonth::from,
                        TreeMap::new,
                        Collectors.counting()))
                .entrySet().stream()
                .map(e -> AdminAnalyticsDTO.MonthlyCount.builder()
                        .year(e.getKey().getYear())
                        .month(e.getKey().getMonthValue())
                        .count(e.getValue())
                        .build())
                .collect(Collectors.toList());
    }

    private static String normalizeUpper(String s) {
        return s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeLower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeEnumToken(String s) {
        return normalizeUpper(s).replace(' ', '_').replace('-', '_');
    }

    private static boolean containsIgnoreCase(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    private static String safeStr(String s) {
        return s == null ? "" : s;
    }

    private static void appendCsvRow(StringBuilder sb, Object... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(escapeCsvCell(cells[i]));
        }
        sb.append("\r\n");
    }

    private static String escapeCsvCell(Object value) {
        String str = value == null ? "" : String.valueOf(value);
        if (!str.isEmpty()) {
            char first = str.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                str = "'" + str;
            }
        }
        return "\"" + str.replace("\"", "\"\"") + "\"";
    }
}
