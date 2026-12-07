package com.placement.demo;

import com.placement.dto.DemoDataSeedSummary;
import com.placement.entity.Company;
import com.placement.entity.Job;
import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.repository.ApplicationRepository;
import com.placement.repository.CompanyRepository;
import com.placement.repository.JobRepository;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Deterministic, idempotent demonstration dataset seeder with dry-run planning
 * and batch-scoped rollback isolation.
 *
 * <p>Uses multi-row SQL inserts via {@link JdbcTemplate} in bounded chunks (instead of
 * 2,400+ sequential Hibernate identity round-trips) so remote cloud seeding on TiDB
 * finishes in a couple of seconds without exceeding proxy HTTP timeouts.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DemoDataSeedService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int MULTI_ROW_CHUNK = 200;
    private static final List<String> APPLICATION_STATUSES = List.of(
            "PENDING", "PENDING", "PENDING", "PENDING",
            "SHORTLISTED", "SHORTLISTED", "SHORTLISTED",
            "SELECTED", "SELECTED",
            "REJECTED"
    );

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CompanyRepository companyRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;

    private record PendingUserRow(
            String fullName,
            String email,
            String passwordHash,
            String role,
            String batchId,
            LocalDateTime createdAt
    ) {
    }

    private record PendingProfileRow(
            Long userId,
            String fullName,
            String department,
            String branch,
            String cgpa,
            String skills,
            String graduationYear,
            String linkedInUrl,
            String githubUrl,
            String portfolioUrl,
            String address,
            String aboutMe,
            String collegeName,
            String preferredRole,
            String batchId
    ) {
    }

    private record PendingCompanyRow(
            String name,
            String industry,
            String website,
            String location,
            String description,
            String companySize,
            LocalDateTime createdAt,
            Long recruiterUserId,
            String batchId
    ) {
    }

    private record PendingJobRow(
            String title,
            String description,
            String eligibility,
            String requiredSkills,
            String location,
            java.math.BigDecimal salaryMin,
            java.math.BigDecimal salaryMax,
            String employmentType,
            String workMode,
            String experience,
            LocalDateTime deadline,
            String status,
            LocalDateTime createdAt,
            Long companyId,
            Long recruiterUserId,
            String batchId
    ) {
    }

    private record PendingApplicationRow(
            Long studentId,
            Long jobId,
            String status,
            LocalDateTime appliedAt,
            String batchId
    ) {
    }

    public String normalizeBatchId(String rawBatchId) {
        if (rawBatchId == null || rawBatchId.isBlank()) {
            return IndianDemoCatalog.DEFAULT_BATCH_ID;
        }
        String clean = rawBatchId.trim().replaceAll("[^A-Za-z0-9._-]", "");
        if (clean.isEmpty()) {
            return IndianDemoCatalog.DEFAULT_BATCH_ID;
        }
        return clean.length() > 64 ? clean.substring(0, 64) : clean;
    }

    @Transactional(readOnly = true)
    public DemoDataSeedSummary dryRun(String rawBatchId) {
        String batchId = normalizeBatchId(rawBatchId);
        List<String> studentEmails = buildStudentEmails();
        List<String> recruiterEmails = buildRecruiterEmails();
        List<String> companyNames = buildCompanyNames();

        List<String> allUserEmails = new ArrayList<>(studentEmails.size() + recruiterEmails.size());
        allUserEmails.addAll(studentEmails);
        allUserEmails.addAll(recruiterEmails);

        Map<String, User> existingUsersByEmail = userRepository.findByEmailIn(allUserEmails).stream()
                .collect(Collectors.toMap(u -> u.getEmail().toLowerCase(), Function.identity(), (a, b) -> a));

        List<Long> existingStudentUserIds = studentEmails.stream()
                .map(existingUsersByEmail::get)
                .filter(Objects::nonNull)
                .map(User::getId)
                .filter(Objects::nonNull)
                .toList();

        List<StudentProfile> existingProfiles = existingStudentUserIds.isEmpty()
                ? List.of()
                : studentProfileRepository.findByUserIdIn(existingStudentUserIds);

        Set<Long> existingProfileUserIds = existingProfiles.stream()
                .map(sp -> sp.getUser() != null ? sp.getUser().getId() : null)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<String, Company> existingCompaniesByName = companyRepository.findByNameIn(companyNames).stream()
                .collect(Collectors.toMap(Company::getName, Function.identity(), (a, b) -> a));

        List<Job> existingDemoJobs = jobRepository.findByDemoDataTrueAndDemoBatchId(batchId);
        Set<String> existingJobKeys = existingDemoJobs.stream()
                .map(j -> jobNaturalKey(j.getCompany() != null ? j.getCompany().getName() : "", j.getTitle()))
                .collect(Collectors.toSet());

        List<Long> existingProfileIds = existingProfiles.stream()
                .map(StudentProfile::getId)
                .filter(Objects::nonNull)
                .toList();

        Set<String> existingAppKeys = existingProfileIds.isEmpty()
                ? Set.of()
                : applicationRepository.findByStudentIdIn(existingProfileIds).stream()
                        .filter(a -> a.getStudent() != null && a.getJob() != null)
                        .map(a -> appKey(a.getStudent().getId(), a.getJob().getId()))
                        .collect(Collectors.toSet());

        int studentsToInsert = 0;
        int profilesToInsert = 0;
        for (String email : studentEmails) {
            User existing = existingUsersByEmail.get(email);
            if (existing == null) {
                studentsToInsert++;
                profilesToInsert++;
            } else if (!existingProfileUserIds.contains(existing.getId())) {
                profilesToInsert++;
            }
        }

        int recruitersToInsert = 0;
        for (String email : recruiterEmails) {
            if (!existingUsersByEmail.containsKey(email)) {
                recruitersToInsert++;
            }
        }

        int companiesToInsert = 0;
        for (String companyName : companyNames) {
            if (!existingCompaniesByName.containsKey(companyName)) {
                companiesToInsert++;
            }
        }

        int jobsToInsert = 0;
        for (int k = 0; k < IndianDemoCatalog.TARGET_JOBS; k++) {
            int companyIdx = k % IndianDemoCatalog.TARGET_COMPANIES;
            IndianDemoCatalog.JobTemplate template = selectJobTemplate(k, companyIdx);
            if (!existingJobKeys.contains(jobNaturalKey(companyNames.get(companyIdx), template.title()))) {
                jobsToInsert++;
            }
        }

        int applicationsToInsert = 0;
        if (existingDemoJobs.isEmpty() || existingProfileIds.isEmpty()) {
            applicationsToInsert = IndianDemoCatalog.TARGET_APPLICATIONS;
        } else {
            Map<String, StudentProfile> profileByEmail = existingProfiles.stream()
                    .filter(sp -> sp.getUser() != null)
                    .collect(Collectors.toMap(sp -> sp.getUser().getEmail().toLowerCase(), Function.identity(), (a, b) -> a));
            Map<String, Job> jobByNaturalKey = existingDemoJobs.stream()
                    .collect(Collectors.toMap(
                            j -> jobNaturalKey(j.getCompany() != null ? j.getCompany().getName() : "", j.getTitle()),
                            Function.identity(),
                            (a, b) -> a));

            int eligibleJobCount = IndianDemoCatalog.TARGET_JOBS - 10;
            for (int i = 0; i < IndianDemoCatalog.TARGET_APPLICATIONS; i++) {
                int studentIdx = i % IndianDemoCatalog.TARGET_STUDENTS;
                int jobIdx = selectEligibleJobIndex(i, eligibleJobCount);
                StudentProfile sp = profileByEmail.get(studentEmails.get(studentIdx));
                int companyIdx = jobIdx % IndianDemoCatalog.TARGET_COMPANIES;
                Job job = jobByNaturalKey.get(jobNaturalKey(companyNames.get(companyIdx), selectJobTemplate(jobIdx, companyIdx).title()));
                if (sp == null || job == null || !existingAppKeys.contains(appKey(sp.getId(), job.getId()))) {
                    applicationsToInsert++;
                }
            }
        }

        long genuineUsers = userRepository.countByDemoDataFalse();
        long existingDemoUsers = userRepository.countByDemoDataTrueAndRole(User.Role.STUDENT)
                + userRepository.countByDemoDataTrueAndRole(User.Role.RECRUITER);

        return DemoDataSeedSummary.builder()
                .batchId(batchId)
                .dryRun(true)
                .rollback(false)
                .targetStudents(IndianDemoCatalog.TARGET_STUDENTS)
                .targetRecruiters(IndianDemoCatalog.TARGET_RECRUITERS)
                .targetCompanies(IndianDemoCatalog.TARGET_COMPANIES)
                .targetJobs(IndianDemoCatalog.TARGET_JOBS)
                .targetApplications(IndianDemoCatalog.TARGET_APPLICATIONS)
                .studentsInserted(studentsToInsert)
                .studentProfilesInserted(profilesToInsert)
                .recruitersInserted(recruitersToInsert)
                .companiesInserted(companiesToInsert)
                .jobsInserted(jobsToInsert)
                .applicationsInserted(applicationsToInsert)
                .studentsSkippedExisting(IndianDemoCatalog.TARGET_STUDENTS - studentsToInsert)
                .recruitersSkippedExisting(IndianDemoCatalog.TARGET_RECRUITERS - recruitersToInsert)
                .companiesSkippedExisting(IndianDemoCatalog.TARGET_COMPANIES - companiesToInsert)
                .jobsSkippedExisting(IndianDemoCatalog.TARGET_JOBS - jobsToInsert)
                .applicationsSkippedExisting(IndianDemoCatalog.TARGET_APPLICATIONS - applicationsToInsert)
                .genuineUsersCount(genuineUsers)
                .totalDemoUsersAfter(existingDemoUsers + studentsToInsert + recruitersToInsert)
                .message("Dry-run plan computed without modifying database records.")
                .build();
    }

    @Transactional
    public DemoDataSeedSummary executeSeed(String rawBatchId) {
        String batchId = normalizeBatchId(rawBatchId);
        LocalDateTime now = LocalDateTime.now();
        String unguessablePasswordHash = passwordEncoder.encode(generateUnguessableSecret());

        List<String> studentEmails = buildStudentEmails();
        List<String> recruiterEmails = buildRecruiterEmails();
        List<String> companyNames = buildCompanyNames();

        List<String> allUserEmails = new ArrayList<>(studentEmails.size() + recruiterEmails.size());
        allUserEmails.addAll(studentEmails);
        allUserEmails.addAll(recruiterEmails);

        Map<String, User> usersByEmail = new HashMap<>();
        userRepository.findByEmailIn(allUserEmails)
                .forEach(u -> usersByEmail.put(u.getEmail().toLowerCase(), u));

        // 1. Multi-row insert missing demo students & recruiters
        List<PendingUserRow> pendingUsers = new ArrayList<>();
        int newStudentsCount = 0;
        int newRecruitersCount = 0;
        int studentsSkipped = 0;
        int recruitersSkipped = 0;

        for (int i = 0; i < IndianDemoCatalog.TARGET_STUDENTS; i++) {
            String email = studentEmails.get(i);
            if (usersByEmail.containsKey(email)) {
                studentsSkipped++;
                continue;
            }
            newStudentsCount++;
            pendingUsers.add(new PendingUserRow(
                    indianFullName(i, 7),
                    email,
                    unguessablePasswordHash,
                    User.Role.STUDENT.name(),
                    batchId,
                    now.minusDays(145 - (i % 130))
            ));
        }

        for (int i = 0; i < IndianDemoCatalog.TARGET_RECRUITERS; i++) {
            String email = recruiterEmails.get(i);
            if (usersByEmail.containsKey(email)) {
                recruitersSkipped++;
                continue;
            }
            newRecruitersCount++;
            pendingUsers.add(new PendingUserRow(
                    indianFullName(i + 550, 11),
                    email,
                    unguessablePasswordHash,
                    User.Role.RECRUITER.name(),
                    batchId,
                    now.minusDays(150 - (i % 90))
            ));
        }

        insertUsersBulk(pendingUsers);
        if (!pendingUsers.isEmpty()) {
            userRepository.findByEmailIn(allUserEmails)
                    .forEach(u -> usersByEmail.put(u.getEmail().toLowerCase(), u));
        }

        // 2. Multi-row insert missing demo StudentProfiles
        List<Long> studentUserIds = studentEmails.stream()
                .map(usersByEmail::get)
                .filter(Objects::nonNull)
                .map(User::getId)
                .toList();

        Map<Long, StudentProfile> profileByUserId = new HashMap<>();
        studentProfileRepository.findByUserIdIn(studentUserIds).forEach(sp -> {
            if (sp.getUser() != null) {
                profileByUserId.put(sp.getUser().getId(), sp);
            }
        });

        List<PendingProfileRow> pendingProfiles = new ArrayList<>();
        for (int i = 0; i < IndianDemoCatalog.TARGET_STUDENTS; i++) {
            User studentUser = usersByEmail.get(studentEmails.get(i));
            if (profileByUserId.containsKey(studentUser.getId())) {
                continue;
            }
            IndianDemoCatalog.CityState cityState = IndianDemoCatalog.CITIES.get(i % IndianDemoCatalog.CITIES.size());
            String college = IndianDemoCatalog.COLLEGES.get((i * 3 + 1) % IndianDemoCatalog.COLLEGES.size());
            IndianDemoCatalog.AcademicTrack track = IndianDemoCatalog.ACADEMIC_TRACKS.get((i * 5 + 2) % IndianDemoCatalog.ACADEMIC_TRACKS.size());
            String gradYear = IndianDemoCatalog.GRADUATION_YEARS.get(i % IndianDemoCatalog.GRADUATION_YEARS.size());
            String cgpa = String.format(java.util.Locale.ROOT, "%.2f", 6.50 + ((i * 17) % 315) / 100.0);
            String slug = "demo-student-" + String.format("%04d", i + 1);

            pendingProfiles.add(new PendingProfileRow(
                    studentUser.getId(),
                    studentUser.getFullName(),
                    track.degreeDepartment(),
                    track.branch(),
                    cgpa,
                    track.skills(),
                    gradYear,
                    "https://" + IndianDemoCatalog.DEMO_EMAIL_DOMAIN + "/in/" + slug,
                    "https://" + IndianDemoCatalog.DEMO_EMAIL_DOMAIN + "/gh/" + slug,
                    "https://" + IndianDemoCatalog.DEMO_EMAIL_DOMAIN + "/portfolio/" + slug,
                    cityState.formatted(),
                    "Final-year " + track.degreeDepartment() + " student at " + college
                            + " seeking " + track.preferredRole() + " opportunities.",
                    college,
                    track.preferredRole(),
                    batchId
            ));
        }

        insertProfilesBulk(pendingProfiles);
        if (!pendingProfiles.isEmpty()) {
            studentProfileRepository.findByUserIdIn(studentUserIds).forEach(sp -> {
                if (sp.getUser() != null) {
                    profileByUserId.put(sp.getUser().getId(), sp);
                }
            });
        }

        List<StudentProfile> orderedStudentProfiles = new ArrayList<>(IndianDemoCatalog.TARGET_STUDENTS);
        for (int i = 0; i < IndianDemoCatalog.TARGET_STUDENTS; i++) {
            orderedStudentProfiles.add(profileByUserId.get(usersByEmail.get(studentEmails.get(i)).getId()));
        }

        // 3. Multi-row insert missing fictional Indian Companies
        Map<String, Company> companyByName = new HashMap<>();
        companyRepository.findByNameIn(companyNames)
                .forEach(c -> companyByName.put(c.getName(), c));

        List<PendingCompanyRow> pendingCompanies = new ArrayList<>();
        int companiesSkipped = 0;
        for (int i = 0; i < IndianDemoCatalog.TARGET_COMPANIES; i++) {
            String companyName = companyNames.get(i);
            if (companyByName.containsKey(companyName)) {
                companiesSkipped++;
                continue;
            }
            User recruiter = usersByEmail.get(recruiterEmails.get(i));
            IndianDemoCatalog.CityState cityState = IndianDemoCatalog.CITIES.get((i * 2) % IndianDemoCatalog.CITIES.size());
            String industry = IndianDemoCatalog.INDUSTRIES.get(i % IndianDemoCatalog.INDUSTRIES.size());
            String size = IndianDemoCatalog.COMPANY_SIZES.get(i % IndianDemoCatalog.COMPANY_SIZES.size());
            String designation = IndianDemoCatalog.RECRUITER_DESIGNATIONS.get(i % IndianDemoCatalog.RECRUITER_DESIGNATIONS.size());

            pendingCompanies.add(new PendingCompanyRow(
                    companyName,
                    industry,
                    "https://company" + String.format("%04d", i + 1) + "." + IndianDemoCatalog.DEMO_EMAIL_DOMAIN,
                    cityState.formatted(),
                    companyName + " is a fictional demonstration engineering organization in "
                            + industry + " headquartered in " + cityState.city() + ". Recruiter contact: "
                            + recruiter.getFullName() + " (" + designation + ").",
                    size,
                    now.minusDays(140 - (i % 80)),
                    recruiter.getId(),
                    batchId
            ));
        }

        insertCompaniesBulk(pendingCompanies);
        if (!pendingCompanies.isEmpty()) {
            companyRepository.findByNameIn(companyNames)
                    .forEach(c -> companyByName.put(c.getName(), c));
        }

        // 4. Multi-row insert missing demo Job postings (180 total: 150 ACTIVE, 20 CLOSED, 10 DRAFT)
        Map<String, Job> existingJobsByKey = new HashMap<>();
        jobRepository.findByDemoDataTrueAndDemoBatchId(batchId).forEach(j -> {
            String cName = j.getCompany() != null ? j.getCompany().getName() : "";
            existingJobsByKey.put(jobNaturalKey(cName, j.getTitle()), j);
        });

        List<PendingJobRow> pendingJobs = new ArrayList<>();
        int jobsSkipped = 0;
        for (int k = 0; k < IndianDemoCatalog.TARGET_JOBS; k++) {
            int companyIdx = k % IndianDemoCatalog.TARGET_COMPANIES;
            String companyName = companyNames.get(companyIdx);
            IndianDemoCatalog.JobTemplate template = selectJobTemplate(k, companyIdx);
            String key = jobNaturalKey(companyName, template.title());
            if (existingJobsByKey.containsKey(key)) {
                jobsSkipped++;
                continue;
            }

            Company company = companyByName.get(companyName);
            User recruiter = company.getRecruiter();
            IndianDemoCatalog.CityState hub = IndianDemoCatalog.CITIES.get((k * 3) % IndianDemoCatalog.CITIES.size());
            String status = k < 150 ? "ACTIVE" : (k < 170 ? "CLOSED" : "DRAFT");
            LocalDateTime createdAt = now.minusDays(120 - (k % 105));
            LocalDateTime deadline = "CLOSED".equals(status)
                    ? now.minusDays(2 + (k % 20))
                    : now.plusDays(30 + (k % 90));

            pendingJobs.add(new PendingJobRow(
                    template.title(),
                    "[Demo Listing] " + template.description() + " Location: " + hub.formatted() + ".",
                    template.eligibility(),
                    template.requiredSkills(),
                    hub.city(),
                    template.salaryMin(),
                    template.salaryMax(),
                    template.employmentType(),
                    template.workMode(),
                    template.experience(),
                    deadline,
                    status,
                    createdAt,
                    company.getId(),
                    recruiter != null ? recruiter.getId() : null,
                    batchId
            ));
        }

        insertJobsBulk(pendingJobs);
        if (!pendingJobs.isEmpty()) {
            jobRepository.findByDemoDataTrueAndDemoBatchId(batchId).forEach(j -> {
                String cName = j.getCompany() != null ? j.getCompany().getName() : "";
                existingJobsByKey.put(jobNaturalKey(cName, j.getTitle()), j);
            });
        }

        List<Job> orderedAllJobs = new ArrayList<>(IndianDemoCatalog.TARGET_JOBS);
        for (int k = 0; k < IndianDemoCatalog.TARGET_JOBS; k++) {
            int companyIdx = k % IndianDemoCatalog.TARGET_COMPANIES;
            IndianDemoCatalog.JobTemplate template = selectJobTemplate(k, companyIdx);
            orderedAllJobs.add(existingJobsByKey.get(jobNaturalKey(companyNames.get(companyIdx), template.title())));
        }

        // 5. Multi-row insert missing Applications (1,000 unique student-job submissions)
        List<Long> orderedProfileIds = orderedStudentProfiles.stream()
                .map(StudentProfile::getId)
                .toList();
        Set<String> existingAppKeys = new HashSet<>();
        applicationRepository.findByStudentIdIn(orderedProfileIds).forEach(a -> {
            if (a.getStudent() != null && a.getJob() != null) {
                existingAppKeys.add(appKey(a.getStudent().getId(), a.getJob().getId()));
            }
        });

        int eligibleJobCount = IndianDemoCatalog.TARGET_JOBS - 10;
        List<PendingApplicationRow> pendingApps = new ArrayList<>();
        int appsSkipped = 0;
        for (int i = 0; i < IndianDemoCatalog.TARGET_APPLICATIONS; i++) {
            int studentIdx = i % IndianDemoCatalog.TARGET_STUDENTS;
            int jobIdx = selectEligibleJobIndex(i, eligibleJobCount);
            StudentProfile student = orderedStudentProfiles.get(studentIdx);
            Job job = orderedAllJobs.get(jobIdx);
            String key = appKey(student.getId(), job.getId());
            if (!existingAppKeys.add(key)) {
                appsSkipped++;
                continue;
            }
            String appStatus = APPLICATION_STATUSES.get((i * 3 + studentIdx) % APPLICATION_STATUSES.size());
            LocalDateTime minAppliedAt = job.getCreatedAt() != null ? job.getCreatedAt().plusHours(6) : now.minusDays(30);
            LocalDateTime candidateAppliedAt = minAppliedAt.plusDays(i % 25);
            LocalDateTime appliedAt = candidateAppliedAt.isAfter(now) ? now.minusHours(1 + (i % 48)) : candidateAppliedAt;

            pendingApps.add(new PendingApplicationRow(
                    student.getId(),
                    job.getId(),
                    appStatus,
                    appliedAt,
                    batchId
            ));
        }

        insertApplicationsBulk(pendingApps);
        entityManager.flush();
        entityManager.clear();

        long genuineUsers = userRepository.countByDemoDataFalse();
        long totalDemoUsers = userRepository.countByDemoDataTrueAndRole(User.Role.STUDENT)
                + userRepository.countByDemoDataTrueAndRole(User.Role.RECRUITER);

        log.info("Demo seed completed [batchId={}]: students+={}, recruiters+={}, companies+={}, jobs+={}, applications+={}",
                batchId, newStudentsCount, newRecruitersCount, pendingCompanies.size(),
                pendingJobs.size(), pendingApps.size());

        return DemoDataSeedSummary.builder()
                .batchId(batchId)
                .dryRun(false)
                .rollback(false)
                .targetStudents(IndianDemoCatalog.TARGET_STUDENTS)
                .targetRecruiters(IndianDemoCatalog.TARGET_RECRUITERS)
                .targetCompanies(IndianDemoCatalog.TARGET_COMPANIES)
                .targetJobs(IndianDemoCatalog.TARGET_JOBS)
                .targetApplications(IndianDemoCatalog.TARGET_APPLICATIONS)
                .studentsInserted(newStudentsCount)
                .studentProfilesInserted(pendingProfiles.size())
                .recruitersInserted(newRecruitersCount)
                .companiesInserted(pendingCompanies.size())
                .jobsInserted(pendingJobs.size())
                .applicationsInserted(pendingApps.size())
                .studentsSkippedExisting(studentsSkipped)
                .recruitersSkippedExisting(recruitersSkipped)
                .companiesSkippedExisting(companiesSkipped)
                .jobsSkippedExisting(jobsSkipped)
                .applicationsSkippedExisting(appsSkipped)
                .genuineUsersCount(genuineUsers)
                .totalDemoUsersAfter(totalDemoUsers)
                .message("Deterministic demo data batch seeded cleanly without sending emails or SMS.")
                .build();
    }

    @Transactional
    public DemoDataSeedSummary rollbackBatch(String rawBatchId) {
        String batchId = normalizeBatchId(rawBatchId);
        int deletedApps = applicationRepository.deleteDemoBatch(batchId);
        int deletedJobs = jobRepository.deleteDemoBatch(batchId);
        int deletedCompanies = companyRepository.deleteDemoBatch(batchId);
        int deletedProfiles = studentProfileRepository.deleteDemoBatch(batchId);
        int deletedUsers = userRepository.deleteDemoBatch(batchId);

        long genuineUsers = userRepository.countByDemoDataFalse();
        long remainingDemoUsers = userRepository.countByDemoDataTrueAndRole(User.Role.STUDENT)
                + userRepository.countByDemoDataTrueAndRole(User.Role.RECRUITER);

        log.info("Demo rollback completed [batchId={}]: apps={}, jobs={}, companies={}, profiles={}, users={}",
                batchId, deletedApps, deletedJobs, deletedCompanies, deletedProfiles, deletedUsers);

        return DemoDataSeedSummary.builder()
                .batchId(batchId)
                .dryRun(false)
                .rollback(true)
                .deletedApplications(deletedApps)
                .deletedJobs(deletedJobs)
                .deletedCompanies(deletedCompanies)
                .deletedStudentProfiles(deletedProfiles)
                .deletedUsers(deletedUsers)
                .genuineUsersCount(genuineUsers)
                .totalDemoUsersAfter(remainingDemoUsers)
                .message("Controlled demo batch rollback completed; genuine production records preserved.")
                .build();
    }

    private void insertUsersBulk(List<PendingUserRow> rows) {
        insertMultiRowChunks(
                "INSERT INTO users (full_name, email, phone_number, pending_phone_number, phone_verified, "
                        + "onboarding_completed, password, role, enabled, email_verified, token_version, "
                        + "is_demo_data, demo_batch_id, created_at) VALUES ",
                "(?, ?, NULL, NULL, false, true, ?, ?, false, true, 0, true, ?, ?)",
                rows,
                (row, args) -> {
                    args.add(row.fullName());
                    args.add(row.email());
                    args.add(row.passwordHash());
                    args.add(row.role());
                    args.add(row.batchId());
                    args.add(Timestamp.valueOf(row.createdAt()));
                }
        );
    }

    private void insertProfilesBulk(List<PendingProfileRow> rows) {
        insertMultiRowChunks(
                "INSERT INTO student_profiles (user_id, full_name, phone, department, branch, cgpa, resume_url, "
                        + "skills, graduation_year, linked_in_url, github_url, portfolio_url, address, about_me, "
                        + "college_name, preferred_role, is_demo_data, demo_batch_id) VALUES ",
                "(?, ?, NULL, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?, true, ?)",
                rows,
                (row, args) -> {
                    args.add(row.userId());
                    args.add(row.fullName());
                    args.add(row.department());
                    args.add(row.branch());
                    args.add(row.cgpa());
                    args.add(row.skills());
                    args.add(row.graduationYear());
                    args.add(row.linkedInUrl());
                    args.add(row.githubUrl());
                    args.add(row.portfolioUrl());
                    args.add(row.address());
                    args.add(row.aboutMe());
                    args.add(row.collegeName());
                    args.add(row.preferredRole());
                    args.add(row.batchId());
                }
        );
    }

    private void insertCompaniesBulk(List<PendingCompanyRow> rows) {
        insertMultiRowChunks(
                "INSERT INTO companies (name, industry, website, location, description, logo, company_size, "
                        + "created_at, updated_at, recruiter_user_id, is_demo_data, demo_batch_id) VALUES ",
                "(?, ?, ?, ?, ?, NULL, ?, ?, NULL, ?, true, ?)",
                rows,
                (row, args) -> {
                    args.add(row.name());
                    args.add(row.industry());
                    args.add(row.website());
                    args.add(row.location());
                    args.add(row.description());
                    args.add(row.companySize());
                    args.add(Timestamp.valueOf(row.createdAt()));
                    args.add(row.recruiterUserId());
                    args.add(row.batchId());
                }
        );
    }

    private void insertJobsBulk(List<PendingJobRow> rows) {
        insertMultiRowChunks(
                "INSERT INTO jobs (title, description, eligibility, required_skills, location, salary_min, salary_max, "
                        + "employment_type, work_mode, experience, deadline, status, created_at, updated_at, "
                        + "company_id, recruiter_user_id, is_demo_data, demo_batch_id) VALUES ",
                "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, true, ?)",
                rows,
                (row, args) -> {
                    args.add(row.title());
                    args.add(row.description());
                    args.add(row.eligibility());
                    args.add(row.requiredSkills());
                    args.add(row.location());
                    args.add(row.salaryMin());
                    args.add(row.salaryMax());
                    args.add(row.employmentType());
                    args.add(row.workMode());
                    args.add(row.experience());
                    args.add(Timestamp.valueOf(row.deadline()));
                    args.add(row.status());
                    args.add(Timestamp.valueOf(row.createdAt()));
                    args.add(row.companyId());
                    args.add(row.recruiterUserId());
                    args.add(row.batchId());
                }
        );
    }

    private void insertApplicationsBulk(List<PendingApplicationRow> rows) {
        insertMultiRowChunks(
                "INSERT INTO applications (student_id, job_id, status, applied_at, is_demo_data, is_practice_application, demo_batch_id) VALUES ",
                "(?, ?, ?, ?, true, false, ?)",
                rows,
                (row, args) -> {
                    args.add(row.studentId());
                    args.add(row.jobId());
                    args.add(row.status());
                    args.add(Timestamp.valueOf(row.appliedAt()));
                    args.add(row.batchId());
                }
        );
    }

    private <T> void insertMultiRowChunks(
            String sqlPrefix,
            String valueTuplePlaceholder,
            List<T> rows,
            java.util.function.BiConsumer<T, List<Object>> binder
    ) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (int start = 0; start < rows.size(); start += MULTI_ROW_CHUNK) {
            int end = Math.min(start + MULTI_ROW_CHUNK, rows.size());
            List<T> chunk = rows.subList(start, end);
            StringBuilder sql = new StringBuilder(sqlPrefix.length() + chunk.size() * (valueTuplePlaceholder.length() + 2));
            sql.append(sqlPrefix);
            List<Object> params = new ArrayList<>(chunk.size() * 16);
            for (int i = 0; i < chunk.size(); i++) {
                if (i > 0) {
                    sql.append(", ");
                }
                sql.append(valueTuplePlaceholder);
                binder.accept(chunk.get(i), params);
            }
            jdbcTemplate.update(sql.toString(), params.toArray());
        }
    }

    private List<String> buildStudentEmails() {
        List<String> emails = new ArrayList<>(IndianDemoCatalog.TARGET_STUDENTS);
        for (int i = 1; i <= IndianDemoCatalog.TARGET_STUDENTS; i++) {
            emails.add(String.format("student%04d@%s", i, IndianDemoCatalog.DEMO_EMAIL_DOMAIN));
        }
        return emails;
    }

    private List<String> buildRecruiterEmails() {
        List<String> emails = new ArrayList<>(IndianDemoCatalog.TARGET_RECRUITERS);
        for (int i = 1; i <= IndianDemoCatalog.TARGET_RECRUITERS; i++) {
            emails.add(String.format("recruiter%04d@%s", i, IndianDemoCatalog.DEMO_EMAIL_DOMAIN));
        }
        return emails;
    }

    private List<String> buildCompanyNames() {
        List<String> names = new ArrayList<>(IndianDemoCatalog.TARGET_COMPANIES);
        Set<String> used = new HashSet<>();
        for (String featured : IndianDemoCatalog.FEATURED_COMPANIES) {
            if (names.size() < IndianDemoCatalog.TARGET_COMPANIES && used.add(featured)) {
                names.add(featured);
            }
        }
        outer:
        for (int s = 0; s < IndianDemoCatalog.COMPANY_SUFFIXES.size(); s++) {
            for (int p = 0; p < IndianDemoCatalog.COMPANY_PREFIXES.size(); p++) {
                String candidate = IndianDemoCatalog.COMPANY_PREFIXES.get(p)
                        + " " + IndianDemoCatalog.COMPANY_SUFFIXES.get(s);
                if (used.add(candidate)) {
                    names.add(candidate);
                    if (names.size() >= IndianDemoCatalog.TARGET_COMPANIES) {
                        break outer;
                    }
                }
            }
        }
        return names;
    }

    private String indianFullName(int index, int surnameStep) {
        String first = IndianDemoCatalog.FIRST_NAMES.get(index % IndianDemoCatalog.FIRST_NAMES.size());
        String last = IndianDemoCatalog.SURNAMES.get(((index / IndianDemoCatalog.FIRST_NAMES.size()) * surnameStep + index * 3)
                % IndianDemoCatalog.SURNAMES.size());
        return first + " " + last;
    }

    private IndianDemoCatalog.JobTemplate selectJobTemplate(int jobIndex, int companyIndex) {
        int slot = jobIndex / IndianDemoCatalog.TARGET_COMPANIES;
        int templateIdx = (companyIndex + slot * 3) % IndianDemoCatalog.JOB_TEMPLATES.size();
        return IndianDemoCatalog.JOB_TEMPLATES.get(templateIdx);
    }

    private int selectEligibleJobIndex(int appIndex, int eligibleJobCount) {
        if (appIndex < IndianDemoCatalog.TARGET_STUDENTS) {
            return (appIndex * 7) % eligibleJobCount;
        }
        int baseStudent = appIndex - IndianDemoCatalog.TARGET_STUDENTS;
        return ((baseStudent * 7) + 31) % eligibleJobCount;
    }

    private static String jobNaturalKey(String companyName, String title) {
        return companyName + "::" + title;
    }

    private static String appKey(Long studentId, Long jobId) {
        return studentId + ":" + jobId;
    }

    private static String generateUnguessableSecret() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
