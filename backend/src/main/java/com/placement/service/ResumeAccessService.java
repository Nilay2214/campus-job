package com.placement.service;

import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.exception.ResourceNotFoundException;
import com.placement.repository.ApplicationRepository;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Service-layer authorization and safe retrieval for student resumes.
 *
 * <p>Runs inside a read-only transaction so lazy {@code StudentProfile.user} and
 * {@code Application -> Job -> Recruiter} associations are resolved safely with
 * {@code spring.jpa.open-in-view=false}.</p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ResumeAccessService {

    private final StudentProfileRepository studentProfileRepository;
    private final ApplicationRepository applicationRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    public FileStorageService.LoadedResume getAuthorizedResume(Long studentId) {
        if (studentId == null) {
            throw new ResourceNotFoundException("Resume not found");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new AccessDeniedException("Authentication required");
        }

        String email = auth.getName();
        User currentUser = userRepository.findByEmail(email)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .orElseThrow(() -> new AccessDeniedException("User account not found"));

        if (!currentUser.isEnabled() || currentUser.getRole() == null) {
            throw new AccessDeniedException("Account is disabled");
        }

        StudentProfile profile = studentProfileRepository.findWithUserById(studentId)
                .or(() -> studentProfileRepository.findById(studentId))
                .orElse(null);

        if (profile == null || profile.getResumeUrl() == null || profile.getResumeUrl().isBlank()) {
            throw new ResourceNotFoundException("Resume not found");
        }

        if (!isAuthorized(currentUser, profile)) {
            throw new AccessDeniedException("Forbidden");
        }

        return fileStorageService.loadAsResource(profile.getResumeUrl())
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found"));
    }

    private boolean isAuthorized(User currentUser, StudentProfile profile) {
        if (currentUser.getRole() == User.Role.ADMIN) {
            return true;
        }

        if (currentUser.getRole() == User.Role.STUDENT) {
            User owner = profile.getUser();
            if (owner == null) {
                return false;
            }
            if (currentUser.getId() != null && owner.getId() != null) {
                return Objects.equals(currentUser.getId(), owner.getId());
            }
            return owner.getEmail() != null && owner.getEmail().equalsIgnoreCase(currentUser.getEmail());
        }

        if (currentUser.getRole() == User.Role.RECRUITER) {
            if (currentUser.getId() == null || profile.getId() == null) {
                return false;
            }
            return applicationRepository.existsByStudentIdAndJobRecruiterId(profile.getId(), currentUser.getId());
        }

        return false;
    }
}
