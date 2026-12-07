package com.placement.service;

import com.placement.dto.ApplicationDTO;
import com.placement.dto.ApplicationStatusRequest;
import com.placement.entity.Application;
import com.placement.entity.Job;
import com.placement.entity.User;
import com.placement.exception.ResourceNotFoundException;
import com.placement.repository.ApplicationRepository;
import com.placement.repository.JobRepository;
import com.placement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Recruiter-facing application review endpoints.
 * Only applications against jobs owned by the authenticated recruiter are visible.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RecruiterApplicationService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("appliedAt", "status", "id");

    private final ApplicationRepository applicationRepository;
    private final JobRepository jobRepository;
    private final UserRepository userRepository;
    private final com.placement.service.MapperService mapperService;

    private User getCurrentRecruiter() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private List<Job> getOwnedJobs(User recruiter) {
        // DB-scoped query (returns only this recruiter's jobs) instead of loading ALL
        // jobs into memory and filtering in Java. Avoids a full-table scan / N+1 pattern.
        return jobRepository.findByRecruiter_Id(recruiter.getId());
    }

    /**
     * List applications across all jobs owned by the recruiter.
     *
     * @param status optional status filter (PENDING, SHORTLISTED, SELECTED, REJECTED) applied server-side
     *               so filtering stays consistent with server-side pagination.
     */
    @Transactional(readOnly = true)
    public Page<ApplicationDTO> listApplications(int page, int size, String sortBy, String direction, Long jobId, String status) {
        User recruiter = getCurrentRecruiter();
        List<Job> ownedJobs = getOwnedJobs(recruiter);

        int safePage = Math.max(page, 0);
        int safeSize = (size <= 0 || size > 100) ? 10 : size;
        String effectiveSortBy = (sortBy == null || !ALLOWED_SORT_FIELDS.contains(sortBy.trim())) ? "appliedAt" : sortBy.trim();
        Sort.Direction effectiveDir = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(effectiveDir, effectiveSortBy));

        String normalizedStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        if (normalizedStatus != null
                && !normalizedStatus.equals("PENDING") && !normalizedStatus.equals("SHORTLISTED")
                && !normalizedStatus.equals("SELECTED") && !normalizedStatus.equals("REJECTED")) {
            throw new IllegalArgumentException("Invalid application status: " + normalizedStatus);
        }

        if (jobId != null) {
            boolean ownsTargetJob = ownedJobs.stream().anyMatch(j -> Objects.equals(j.getId(), jobId));
            if (!ownsTargetJob) {
                throw new ResourceNotFoundException("Job not found or not owned by you");
            }
        }

        if (ownedJobs.isEmpty()) {
            return Page.empty(pageable);
        }

        Page<Application> appPage;
        if (jobId != null && normalizedStatus != null) {
            appPage = applicationRepository.findByJobIdAndJobInAndStatus(jobId, ownedJobs, normalizedStatus, pageable);
        } else if (jobId != null) {
            appPage = applicationRepository.findByJobIdAndJobIn(jobId, ownedJobs, pageable);
        } else if (normalizedStatus != null) {
            appPage = applicationRepository.findByJobInAndStatus(ownedJobs, normalizedStatus, pageable);
        } else {
            appPage = applicationRepository.findByJobIn(ownedJobs, pageable);
        }

        return appPage.map(mapperService::applicationToDTO);
    }

    /**
     * Retrieve candidate details & applications scoped strictly to jobs owned by the recruiter.
     * Rejects access with 404 if the student has not applied to any job owned by this recruiter.
     */
    @Transactional(readOnly = true)
    public List<ApplicationDTO> getCandidateApplications(Long studentId) {
        if (studentId == null) {
            throw new ResourceNotFoundException("Candidate not found");
        }
        User recruiter = getCurrentRecruiter();
        List<Application> apps = applicationRepository.findByStudentIdAndJobRecruiterIdOrderByAppliedAtDesc(
                studentId, recruiter.getId());
        if (apps == null || apps.isEmpty()) {
            throw new ResourceNotFoundException("Candidate not found or has not applied to your jobs");
        }
        return apps.stream()
                .map(mapperService::applicationToDTO)
                .collect(Collectors.toList());
    }

    /**
     * Update the status of an application for a job owned by the recruiter.
     */
    public ApplicationDTO updateStatus(Long applicationId, ApplicationStatusRequest request) {
        String newStatus = request.getStatus() == null ? null : request.getStatus().trim().toUpperCase();
        if (newStatus == null || newStatus.isBlank()) {
            throw new IllegalArgumentException("status is required");
        }
        if (!newStatus.equals("PENDING") && !newStatus.equals("SHORTLISTED")
                && !newStatus.equals("SELECTED") && !newStatus.equals("REJECTED")) {
            throw new IllegalArgumentException("Invalid application status: " + newStatus);
        }

        User recruiter = getCurrentRecruiter();
        List<Long> ownedJobIds = getOwnedJobs(recruiter).stream()
                .map(Job::getId)
                .collect(Collectors.toList());

        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));

        if (application.getJob() == null || !ownedJobIds.contains(application.getJob().getId())
                || application.isPracticeApplication() || application.isDemoData()) {
            throw new ResourceNotFoundException("Application not found or not for a job you own");
        }

        application.setStatus(newStatus);
        return mapperService.applicationToDTO(applicationRepository.save(application));
    }
}
