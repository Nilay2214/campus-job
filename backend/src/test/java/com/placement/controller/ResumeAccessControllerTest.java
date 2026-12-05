package com.placement.controller;

import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.exception.ResourceNotFoundException;
import com.placement.repository.ApplicationRepository;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import com.placement.service.FileStorageService;
import com.placement.service.ResumeAccessService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Authorization matrix and file security tests for {@link ResumeAccessService}
 * and {@link ResumeAccessController}.
 */
class ResumeAccessControllerTest {

    @TempDir
    Path tempDir;

    private StudentProfileRepository studentRepo;
    private ApplicationRepository applicationRepo;
    private UserRepository userRepo;
    private FileStorageService fileStorageService;
    private ResumeAccessService resumeAccessService;
    private ResumeAccessController controller;

    private User ownerUser;
    private StudentProfile ownerProfile;
    private String validFilename;

    @BeforeEach
    void setUp() throws Exception {
        studentRepo = mock(StudentProfileRepository.class);
        applicationRepo = mock(ApplicationRepository.class);
        userRepo = mock(UserRepository.class);
        fileStorageService = new FileStorageService(tempDir.toString());
        resumeAccessService = new ResumeAccessService(studentRepo, applicationRepo, userRepo, fileStorageService);
        controller = new ResumeAccessController(resumeAccessService);

        ownerUser = User.builder().id(1L).email("student@example.com").role(User.Role.STUDENT).enabled(true).build();
        ownerProfile = StudentProfile.builder().id(10L).user(ownerUser).build();

        validFilename = "a1b2c3d4e5f60718293a4b5c6d7e8f90.pdf";
        Files.write(tempDir.resolve(validFilename), new byte[]{'%', 'P', 'D', 'F', '-', '1', '.', '7'});
        ownerProfile.setResumeUrl("/uploads/resumes/" + validFilename);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(User user) {
        when(userRepo.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        user.getEmail(),
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
    }

    @Test
    void ownerStudent_canDownloadOwnResume_withSafePdfHeaders() {
        authenticate(ownerUser);
        when(studentRepo.findWithUserById(10L)).thenReturn(Optional.of(ownerProfile));

        ResponseEntity<Resource> resp = controller.getResume(10L);

        assertEquals(HttpStatus.OK, resp.getStatusCode());
        assertNotNull(resp.getBody());
        assertEquals(MediaType.APPLICATION_PDF, resp.getHeaders().getContentType());
        String disposition = resp.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertNotNull(disposition);
        assertTrue(disposition.startsWith("attachment;"), "Resume downloads must use Content-Disposition: attachment");
        assertTrue(disposition.contains(validFilename));
        assertFalse(disposition.contains("/") || disposition.contains("\\"));
        assertEquals("nosniff", resp.getHeaders().getFirst("X-Content-Type-Options"));
    }

    @Test
    void otherStudent_cannotDownloadResume_forbidden() {
        User otherStudent = User.builder().id(99L).email("other@example.com").role(User.Role.STUDENT).enabled(true).build();
        authenticate(otherStudent);
        when(studentRepo.findWithUserById(10L)).thenReturn(Optional.of(ownerProfile));

        assertThrows(AccessDeniedException.class, () -> controller.getResume(10L));
    }

    @Test
    void unrelatedRecruiter_cannotDownloadResume_forbidden() {
        User recruiter = User.builder().id(2L).email("recruiter@example.com").role(User.Role.RECRUITER).enabled(true).build();
        authenticate(recruiter);
        when(studentRepo.findWithUserById(10L)).thenReturn(Optional.of(ownerProfile));
        when(applicationRepo.existsByStudentIdAndJobRecruiterId(10L, 2L)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> controller.getResume(10L));
    }

    @Test
    void authorizedRecruiter_canDownloadResume() {
        User recruiter = User.builder().id(2L).email("recruiter@example.com").role(User.Role.RECRUITER).enabled(true).build();
        authenticate(recruiter);
        when(studentRepo.findWithUserById(10L)).thenReturn(Optional.of(ownerProfile));
        when(applicationRepo.existsByStudentIdAndJobRecruiterId(10L, 2L)).thenReturn(true);

        ResponseEntity<Resource> resp = controller.getResume(10L);

        assertEquals(HttpStatus.OK, resp.getStatusCode());
        assertNotNull(resp.getBody());
    }

    @Test
    void admin_canDownloadAnyResume() {
        User admin = User.builder().id(3L).email("admin@example.com").role(User.Role.ADMIN).enabled(true).build();
        authenticate(admin);
        when(studentRepo.findWithUserById(10L)).thenReturn(Optional.of(ownerProfile));

        ResponseEntity<Resource> resp = controller.getResume(10L);

        assertEquals(HttpStatus.OK, resp.getStatusCode());
        assertNotNull(resp.getBody());
    }

    @Test
    void missingProfile_returnsNotFound() {
        User admin = User.builder().id(3L).email("admin@example.com").role(User.Role.ADMIN).enabled(true).build();
        authenticate(admin);
        when(studentRepo.findWithUserById(9999L)).thenReturn(Optional.empty());
        when(studentRepo.findById(9999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> controller.getResume(9999L));
    }

    @Test
    void profileWithoutResume_returnsNotFound() {
        authenticate(ownerUser);
        StudentProfile noResume = StudentProfile.builder().id(11L).user(ownerUser).resumeUrl("").build();
        when(studentRepo.findWithUserById(11L)).thenReturn(Optional.of(noResume));

        assertThrows(ResourceNotFoundException.class, () -> controller.getResume(11L));
    }

    @Test
    void pathTraversalResumeUrl_rejectedAsNotFoundWithoutExposingPaths() {
        authenticate(ownerUser);
        StudentProfile traversalProfile = StudentProfile.builder()
                .id(12L)
                .user(ownerUser)
                .resumeUrl("/uploads/resumes/../../etc/passwd")
                .build();
        when(studentRepo.findWithUserById(12L)).thenReturn(Optional.of(traversalProfile));

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> controller.getResume(12L));
        assertEquals("Resume not found", ex.getMessage());
    }
}
