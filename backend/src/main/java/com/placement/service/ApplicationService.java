package com.placement.service;

import com.placement.dto.ApplicationDTO;
import com.placement.entity.Application;
import com.placement.entity.Job;
import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.exception.ResourceNotFoundException;
import com.placement.repository.ApplicationRepository;
import com.placement.repository.JobRepository;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@Transactional
public class ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final JobRepository jobRepository;
    private final UserRepository userRepository;
    private final MapperService mapperService;
    private final StudentProfileInitializer studentProfileInitializer;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            StudentProfileRepository studentProfileRepository,
            JobRepository jobRepository,
            UserRepository userRepository,
            MapperService mapperService) {
        this(applicationRepository, studentProfileRepository, jobRepository, userRepository, mapperService, null);
    }

    @Autowired
    public ApplicationService(
            ApplicationRepository applicationRepository,
            StudentProfileRepository studentProfileRepository,
            JobRepository jobRepository,
            UserRepository userRepository,
            MapperService mapperService,
            StudentProfileInitializer studentProfileInitializer) {
        this.applicationRepository = applicationRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.jobRepository = jobRepository;
        this.userRepository = userRepository;
        this.mapperService = mapperService;
        this.studentProfileInitializer = studentProfileInitializer;
    }

    public ApplicationDTO applyToJob(Long jobId) {
        if (jobId == null) throw new IllegalArgumentException("jobId is required");

        StudentProfile student = getAuthenticatedStudent();
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found with id: " + jobId));
        if (!Objects.equals(job.getStatus(), "ACTIVE")) {
            throw new IllegalArgumentException("Job is not active");
        }
        if (job.getDeadline() != null && job.getDeadline().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Job application deadline has passed");
        }
        if (applicationRepository.existsByStudentIdAndJobId(student.getId(), jobId)) {
            throw new IllegalArgumentException("Application already exists for this job");
        }

        boolean practiceApplication = job.isDemoData()
                || (job.getCompany() != null && job.getCompany().isDemoData());
        Application application = Application.builder()
                .student(student)
                .job(job)
                .status("PENDING")
                .appliedAt(LocalDateTime.now())
                .demoData(practiceApplication)
                .practiceApplication(practiceApplication)
                .demoBatchId(practiceApplication ? job.getDemoBatchId() : null)
                .build();
        try {
            return mapperService.applicationToDTO(applicationRepository.save(application));
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalArgumentException("Application already exists for this job");
        }
    }

    public List<ApplicationDTO> getMyApplications() {
        StudentProfile student = getAuthenticatedStudent();
        return applicationRepository.findByStudent(student).stream()
                .map(mapperService::applicationToDTO)
                .toList();
    }

    public void withdrawApplication(Long applicationId) {
        if (applicationId == null) throw new IllegalArgumentException("applicationId is required");
        StudentProfile student = getAuthenticatedStudent();
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));
        if (application.getStudent() == null || application.getStudent().getId() == null) {
            throw new IllegalArgumentException("Application ownership is invalid");
        }
        if (!Objects.equals(application.getStudent().getId(), student.getId())) {
            throw new AccessDeniedException("Forbidden");
        }
        if (!Objects.equals(application.getStatus(), "PENDING")) {
            throw new IllegalStateException("Application cannot be withdrawn in its current status");
        }
        applicationRepository.delete(application);
    }

    private StudentProfile getAuthenticatedStudent() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (studentProfileInitializer != null) {
            return studentProfileInitializer.getOrCreateProfile(user);
        }
        return studentProfileRepository.findByUser(user)
                .orElseGet(() -> {
                    StudentProfile profile = new StudentProfile();
                    profile.setUser(user);
                    return studentProfileRepository.save(profile);
                });
    }
}
