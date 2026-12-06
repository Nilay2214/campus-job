package com.placement.service;

import com.placement.dto.StudentProfileDTO;
import com.placement.dto.StudentProfileRequest;
import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
public class StudentService {

    private final StudentProfileRepository studentProfileRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final MapperService mapperService;
    private final StudentProfileInitializer studentProfileInitializer;

    @Autowired
    public StudentService(
            StudentProfileRepository studentProfileRepository,
            UserRepository userRepository,
            FileStorageService fileStorageService,
            MapperService mapperService,
            StudentProfileInitializer studentProfileInitializer) {
        this.studentProfileRepository = studentProfileRepository;
        this.userRepository = userRepository;
        this.fileStorageService = fileStorageService;
        this.mapperService = mapperService;
        this.studentProfileInitializer = studentProfileInitializer;
    }

    public StudentService(
            StudentProfileRepository studentProfileRepository,
            UserRepository userRepository,
            FileStorageService fileStorageService,
            MapperService mapperService) {
        this(studentProfileRepository, userRepository, fileStorageService, mapperService, null);
    }

    public StudentService(
            StudentProfileRepository studentProfileRepository,
            UserRepository userRepository,
            FileStorageService fileStorageService) {
        this(studentProfileRepository, userRepository, fileStorageService, new MapperService(), null);
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    public StudentProfileDTO saveOrUpdateProfile(StudentProfileRequest request) {
        User user = getCurrentUser();

        StudentProfile profile = studentProfileInitializer != null
                ? studentProfileInitializer.getOrCreateProfile(user)
                : studentProfileRepository.findWithUserByUser(user)
                        .or(() -> studentProfileRepository.findByUser(user))
                        .orElseGet(() -> StudentProfile.builder().user(user).build());

        if (request.getFullName() != null) {
            profile.setFullName(request.getFullName().trim());
        }
        if (request.getPhone() != null) {
            profile.setPhone(request.getPhone().trim());
        }
        if (request.getDepartment() != null) {
            profile.setDepartment(request.getDepartment().trim());
        }
        if (request.getBranch() != null) {
            profile.setBranch(request.getBranch().trim());
        }
        if (request.getCgpa() != null) {
            profile.setCgpa(request.getCgpa().trim());
        }
        // SECURITY: resumeUrl is intentionally NEVER updated from StudentProfileRequest.
        // Only uploadResume() and deleteResume() may modify profile.resumeUrl.
        if (request.getSkills() != null) {
            profile.setSkills(request.getSkills().trim());
        }
        if (request.getGraduationYear() != null) {
            profile.setGraduationYear(request.getGraduationYear().trim());
        }
        if (request.getLinkedInUrl() != null) {
            profile.setLinkedInUrl(request.getLinkedInUrl().trim());
        }
        if (request.getGithubUrl() != null) {
            profile.setGithubUrl(request.getGithubUrl().trim());
        }
        if (request.getPortfolioUrl() != null) {
            profile.setPortfolioUrl(request.getPortfolioUrl().trim());
        }
        if (request.getAddress() != null) {
            profile.setAddress(request.getAddress().trim());
        }
        if (request.getAboutMe() != null) {
            profile.setAboutMe(request.getAboutMe().trim());
        }

        StudentProfile saved = studentProfileRepository.save(profile);
        return mapperService.studentProfileToDTO(saved);
    }

    public StudentProfileDTO getProfile() {
        User user = getCurrentUser();

        // Return the existing profile when present; otherwise auto-create an empty
        // profile linked to the authenticated user safely under concurrent dashboard requests.
        StudentProfile profile = studentProfileInitializer != null
                ? studentProfileInitializer.getOrCreateProfile(user)
                : studentProfileRepository.findWithUserByUser(user)
                        .or(() -> studentProfileRepository.findByUser(user))
                        .orElseGet(() -> {
                            StudentProfile empty = new StudentProfile();
                            empty.setUser(user);
                            return studentProfileRepository.save(empty);
                        });
        return mapperService.studentProfileToDTO(profile);
    }

    /**
     * Delete the authenticated student's resume: clears the DB reference and
     * removes the physical file if it exists. Safe when the file is already missing.
     */
    public void deleteResume() {
        User user = getCurrentUser();

        StudentProfile profile = studentProfileRepository.findByUser(user).orElse(null);
        if (profile == null || profile.getResumeUrl() == null || profile.getResumeUrl().isBlank()) {
            return;
        }

        String existingUrl = profile.getResumeUrl();
        profile.setResumeUrl(null);
        studentProfileRepository.save(profile);

        fileStorageService.delete(existingUrl);
    }

    public String uploadResume(MultipartFile resume) {
        if (resume == null || resume.isEmpty()) {
            throw new IllegalArgumentException("Resume file is required");
        }

        User user = getCurrentUser();
        String resumeUrl = fileStorageService.store(resume);

        StudentProfile profile = studentProfileInitializer != null
                ? studentProfileInitializer.getOrCreateProfile(user)
                : studentProfileRepository.findByUser(user)
                        .orElseGet(() -> {
                            StudentProfile p = new StudentProfile();
                            p.setUser(user);
                            return p;
                        });
        String previousResumeUrl = profile.getResumeUrl();
        profile.setResumeUrl(resumeUrl);
        studentProfileRepository.save(profile);

        if (previousResumeUrl != null && !previousResumeUrl.isBlank() && !previousResumeUrl.equals(resumeUrl)) {
            fileStorageService.delete(previousResumeUrl);
        }

        return resumeUrl;
    }
}
