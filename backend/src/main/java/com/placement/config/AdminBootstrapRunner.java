package com.placement.config;

import com.placement.entity.User;
import com.placement.repository.UserRepository;
import com.placement.service.LoginAttemptService;
import com.placement.validation.PasswordPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Production-safe, opt-in administrator account bootstrap and recovery runner.
 *
 * <p>Security Guarantees:
 * <ul>
 *   <li>Disabled by default (ADMIN_BOOTSTRAP_ENABLED=false).</li>
 *   <li>Requires explicit ADMIN_EMAIL and strong ADMIN_PASSWORD when enabled.</li>
 *   <li>NEVER falls back to default passwords like "admin123" in production.</li>
 *   <li>Creates an administrator ONLY if the email does not exist.</li>
 *   <li>If the email belongs to a non-admin account, NEVER auto-promotes it (prevents privilege escalation).</li>
 *   <li>If an admin account exists, normal startup never modifies its credentials.</li>
 *   <li>Password recovery requires deliberate ADMIN_PASSWORD_RESET_ENABLED=true and is restricted to existing ADMIN accounts.</li>
 *   <li>Never logs passwords, hashes, or secrets.</li>
 * </ul>
 */
@Component
@Slf4j
@Order(5)
public class AdminBootstrapRunner implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;

    @Value("${app.admin.bootstrap.enabled:false}")
    private boolean bootstrapEnabled;

    @Value("${app.admin.bootstrap.email:}")
    private String bootstrapEmail;

    @Value("${app.admin.bootstrap.password:}")
    private String bootstrapPassword;

    @Value("${app.admin.bootstrap.name:System Administrator}")
    private String bootstrapName;

    @Value("${app.admin.reset.enabled:false}")
    private boolean resetEnabled;

    @Value("${app.admin.reset.email:}")
    private String resetEmail;

    @Value("${app.admin.reset.password:}")
    private String resetPassword;

    public AdminBootstrapRunner(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            LoginAttemptService loginAttemptService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptService = loginAttemptService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (bootstrapEnabled) {
            handleBootstrap();
        }

        if (resetEnabled) {
            handlePasswordReset();
        }
    }

    private void handleBootstrap() {
        log.info("Admin bootstrap is enabled. Processing bootstrap request...");

        String cleanEmail = normalizeEmail(bootstrapEmail);
        if (cleanEmail.isEmpty()) {
            log.error("Admin bootstrap failed: ADMIN_EMAIL must be explicitly configured when ADMIN_BOOTSTRAP_ENABLED=true.");
            return;
        }

        String password = bootstrapPassword == null ? "" : bootstrapPassword.trim();
        if (!PasswordPolicy.isValidNewPassword(password)) {
            log.error("Admin bootstrap failed: ADMIN_PASSWORD must be 8 to 72 bytes long and cannot be blank. Predictable default passwords are prohibited.");
            return;
        }

        Optional<User> existingUserOpt = userRepository.findByEmailIgnoreCase(cleanEmail);
        if (existingUserOpt.isPresent()) {
            User existing = existingUserOpt.get();
            if (existing.getRole() != User.Role.ADMIN) {
                log.error("Admin bootstrap aborted: An account with email [{}] already exists but has role [{}]. "
                        + "Automatic promotion to ADMIN is prohibited to prevent privilege escalation. "
                        + "A database administrator must verify and adjust the role manually in the database if intended.",
                        cleanEmail, existing.getRole());
            } else {
                log.info("Admin bootstrap skipped: Administrator account [{}] already exists. "
                        + "No credentials or roles were altered during startup.", cleanEmail);
            }
            return;
        }

        User admin = User.builder()
                .fullName(bootstrapName != null && !bootstrapName.isBlank() ? bootstrapName.trim() : "System Administrator")
                .email(cleanEmail)
                .password(passwordEncoder.encode(password))
                .role(User.Role.ADMIN)
                .enabled(true)
                .build();

        userRepository.save(admin);
        log.info("Admin bootstrap succeeded: Created new administrator account [{}]. "
                + "Please set ADMIN_BOOTSTRAP_ENABLED=false in Render to disable bootstrap mode.", cleanEmail);
    }

    private void handlePasswordReset() {
        log.info("Admin password reset is enabled. Processing deliberate reset request...");

        String cleanEmail = normalizeEmail(resetEmail != null && !resetEmail.isBlank() ? resetEmail : bootstrapEmail);
        if (cleanEmail.isEmpty()) {
            log.error("Admin password reset failed: ADMIN_EMAIL must be explicitly configured when ADMIN_PASSWORD_RESET_ENABLED=true.");
            return;
        }

        String password = resetPassword != null && !resetPassword.isBlank() ? resetPassword.trim() : (bootstrapPassword != null ? bootstrapPassword.trim() : "");
        if (!PasswordPolicy.isValidNewPassword(password)) {
            log.error("Admin password reset failed: A new password between 8 and 72 bytes must be provided via ADMIN_PASSWORD.");
            return;
        }

        Optional<User> existingUserOpt = userRepository.findByEmailIgnoreCase(cleanEmail);
        if (existingUserOpt.isEmpty()) {
            log.error("Admin password reset aborted: No account exists with email [{}]. Reset can only be performed on an existing ADMIN account.", cleanEmail);
            return;
        }

        User user = existingUserOpt.get();
        if (user.getRole() != User.Role.ADMIN) {
            log.error("Admin password reset aborted: Account with email [{}] has role [{}] and is NOT an ADMIN. "
                    + "Password reset via operator override is strictly restricted to ADMIN accounts.",
                    cleanEmail, user.getRole());
            return;
        }

        user.setPassword(passwordEncoder.encode(password));
        user.setEnabled(true);
        user.incrementTokenVersion();
        userRepository.save(user);
        loginAttemptService.onSuccessfulLogin(cleanEmail);

        log.info("Admin password reset succeeded: Updated password for administrator [{}] and cleared login lockouts. "
                + "Please set ADMIN_PASSWORD_RESET_ENABLED=false immediately.", cleanEmail);
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
