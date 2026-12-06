package com.placement.service;

import com.placement.repository.EmailVerificationTokenRepository;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Periodically removes expired and consumed password-reset, email-verification, and OTP tokens
 * while retaining recent records long enough to preserve hourly rate-limit windows.
 */
@Service
@Slf4j
public class TokenCleanupService {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final MobileOtpTokenRepository mobileOtpTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;

    @Value("${app.tokens.cleanup-retention-hours:2}")
    private long retentionHours;

    public TokenCleanupService(
            PasswordResetTokenRepository passwordResetTokenRepository,
            MobileOtpTokenRepository mobileOtpTokenRepository) {
        this(passwordResetTokenRepository, mobileOtpTokenRepository, null);
    }

    @Autowired
    public TokenCleanupService(
            PasswordResetTokenRepository passwordResetTokenRepository,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository) {
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.mobileOtpTokenRepository = mobileOtpTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
    }

    @Scheduled(fixedDelayString = "${app.tokens.cleanup-interval-ms:3600000}")
    @Transactional
    public void cleanupExpiredTokens() {
        LocalDateTime now = LocalDateTime.now();
        long safeHours = Math.max(2L, retentionHours);
        LocalDateTime cutoff = now.minusHours(safeHours);

        int deletedReset = passwordResetTokenRepository.deleteExpiredOrUsedBefore(cutoff);
        int deletedOtp = mobileOtpTokenRepository.deleteStaleTokens(cutoff, now);
        int deletedVerification = emailVerificationTokenRepository != null
                ? emailVerificationTokenRepository.deleteExpiredOrUsedBefore(cutoff)
                : 0;

        if (deletedReset > 0 || deletedOtp > 0 || deletedVerification > 0) {
            log.info("Token cleanup removed {} stale password-reset token(s), {} stale OTP token(s), and {} stale email-verification token(s).",
                    deletedReset, deletedOtp, deletedVerification);
        }
    }
}
