package com.placement.service;

import com.placement.repository.EmailVerificationTokenRepository;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import com.placement.repository.SmsOutboxMessageRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Periodically removes expired and consumed password-reset, email-verification, OTP, and outbox records
 * while retaining recent records long enough to preserve hourly rate-limit windows.
 */
@Service
@Slf4j
public class TokenCleanupService {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final MobileOtpTokenRepository mobileOtpTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final SmsOutboxMessageRepository smsOutboxMessageRepository;

    @Value("${app.tokens.cleanup-retention-hours:2}")
    private long retentionHours;

    public TokenCleanupService(
            PasswordResetTokenRepository passwordResetTokenRepository,
            MobileOtpTokenRepository mobileOtpTokenRepository) {
        this(passwordResetTokenRepository, mobileOtpTokenRepository, null, null);
    }

    public TokenCleanupService(
            PasswordResetTokenRepository passwordResetTokenRepository,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository) {
        this(passwordResetTokenRepository, mobileOtpTokenRepository, emailVerificationTokenRepository, null);
    }

    @Autowired
    public TokenCleanupService(
            PasswordResetTokenRepository passwordResetTokenRepository,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            SmsOutboxMessageRepository smsOutboxMessageRepository) {
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.mobileOtpTokenRepository = mobileOtpTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.smsOutboxMessageRepository = smsOutboxMessageRepository;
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
        int deletedOutbox = smsOutboxMessageRepository != null
                ? smsOutboxMessageRepository.deleteStaleOutboxMessages(cutoff)
                : 0;

        if (deletedReset > 0 || deletedOtp > 0 || deletedVerification > 0 || deletedOutbox > 0) {
            log.info("Token cleanup removed {} stale password-reset token(s), {} stale OTP token(s), {} stale email-verification token(s), and {} stale SMS outbox record(s).",
                    deletedReset, deletedOtp, deletedVerification, deletedOutbox);
        }
    }
}
