package com.placement.config;

import com.placement.entity.User;
import com.placement.repository.UserRepository;
import com.placement.service.LoginAttemptService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private LoginAttemptService loginAttemptService;

    private AdminBootstrapRunner runner;

    @BeforeEach
    void setUp() {
        runner = new AdminBootstrapRunner(userRepository, passwordEncoder, loginAttemptService);
    }

    @Test
    @DisplayName("Bootstrap is disabled by default and performs no database writes")
    void disabledByDefault_doesNothing() {
        ReflectionTestUtils.setField(runner, "bootstrapEnabled", false);
        ReflectionTestUtils.setField(runner, "resetEnabled", false);

        runner.run();

        verifyNoInteractions(userRepository);
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    @DisplayName("Bootstrap enabled: fails safely when ADMIN_EMAIL is missing")
    void bootstrapEnabled_whenMissingEmail_abortsSafely() {
        ReflectionTestUtils.setField(runner, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(runner, "bootstrapEmail", "");
        ReflectionTestUtils.setField(runner, "bootstrapPassword", "SuperSecurePassword123!");

        runner.run();

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Bootstrap enabled: fails safely when ADMIN_PASSWORD is too short")
    void bootstrapEnabled_whenPasswordTooShort_abortsSafely() {
        ReflectionTestUtils.setField(runner, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(runner, "bootstrapEmail", "admin@placement.com");
        ReflectionTestUtils.setField(runner, "bootstrapPassword", "short"); // < 8 characters

        runner.run();

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Bootstrap enabled: creates ADMIN with BCrypt hash when account does not exist")
    void bootstrapEnabled_whenValid_createsAdminWithBcryptHash() {
        ReflectionTestUtils.setField(runner, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(runner, "bootstrapEmail", "admin@placement.com");
        ReflectionTestUtils.setField(runner, "bootstrapPassword", "SuperSecurePassword123!");
        ReflectionTestUtils.setField(runner, "bootstrapName", "Primary Admin");

        when(userRepository.findByEmailIgnoreCase("admin@placement.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("SuperSecurePassword123!")).thenReturn("$2a$10$hashedAdminPassword");

        runner.run();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());

        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("admin@placement.com");
        assertThat(saved.getPassword()).isEqualTo("$2a$10$hashedAdminPassword");
        assertThat(saved.getRole()).isEqualTo(User.Role.ADMIN);
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.getFullName()).isEqualTo("Primary Admin");
    }

    @Test
    @DisplayName("Bootstrap enabled: does not modify or duplicate an already-existing ADMIN")
    void bootstrapEnabled_whenAdminAlreadyExists_doesNotModifyOrDuplicate() {
        ReflectionTestUtils.setField(runner, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(runner, "bootstrapEmail", "admin@placement.com");
        ReflectionTestUtils.setField(runner, "bootstrapPassword", "SuperSecurePassword123!");

        User existingAdmin = User.builder()
                .id(1L)
                .email("admin@placement.com")
                .password("$2a$10$existingHash")
                .role(User.Role.ADMIN)
                .enabled(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("admin@placement.com")).thenReturn(Optional.of(existingAdmin));

        runner.run();

        verify(userRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    @DisplayName("Bootstrap enabled: NEVER automatically promotes an existing non-admin user")
    void bootstrapEnabled_whenNonAdminExists_refusesAutomaticPromotion() {
        ReflectionTestUtils.setField(runner, "bootstrapEnabled", true);
        ReflectionTestUtils.setField(runner, "bootstrapEmail", "student@example.com");
        ReflectionTestUtils.setField(runner, "bootstrapPassword", "SuperSecurePassword123!");

        User existingStudent = User.builder()
                .id(2L)
                .email("student@example.com")
                .password("$2a$10$studentHash")
                .role(User.Role.STUDENT)
                .enabled(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(existingStudent));

        runner.run();

        verify(userRepository, never()).save(any());
        assertThat(existingStudent.getRole()).isEqualTo(User.Role.STUDENT); // untouched
    }

    @Test
    @DisplayName("Password recovery: updates password and clears lockout for existing ADMIN")
    void resetEnabled_whenTargetIsAdmin_updatesPasswordAndClearsLockout() {
        ReflectionTestUtils.setField(runner, "resetEnabled", true);
        ReflectionTestUtils.setField(runner, "resetEmail", "admin@placement.com");
        ReflectionTestUtils.setField(runner, "resetPassword", "NewStrongRecoveryPassword123!");

        User existingAdmin = User.builder()
                .id(1L)
                .email("admin@placement.com")
                .password("$2a$10$oldHash")
                .role(User.Role.ADMIN)
                .enabled(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("admin@placement.com")).thenReturn(Optional.of(existingAdmin));
        when(passwordEncoder.encode("NewStrongRecoveryPassword123!")).thenReturn("$2a$10$newHashedPassword");

        runner.run();

        verify(userRepository).save(existingAdmin);
        assertThat(existingAdmin.getPassword()).isEqualTo("$2a$10$newHashedPassword");
        assertThat(existingAdmin.isEnabled()).isTrue();
        verify(loginAttemptService).onSuccessfulLogin("admin@placement.com");
    }

    @Test
    @DisplayName("Password recovery: refuses to reset password for non-admin account")
    void resetEnabled_whenTargetIsNotAdmin_refusesToReset() {
        ReflectionTestUtils.setField(runner, "resetEnabled", true);
        ReflectionTestUtils.setField(runner, "resetEmail", "recruiter@placement.com");
        ReflectionTestUtils.setField(runner, "resetPassword", "NewPassword123!");

        User existingRecruiter = User.builder()
                .id(3L)
                .email("recruiter@placement.com")
                .password("$2a$10$recruiterHash")
                .role(User.Role.RECRUITER)
                .enabled(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("recruiter@placement.com")).thenReturn(Optional.of(existingRecruiter));

        runner.run();

        verify(userRepository, never()).save(any());
        assertThat(existingRecruiter.getPassword()).isEqualTo("$2a$10$recruiterHash");
        verifyNoInteractions(loginAttemptService);
    }
}
