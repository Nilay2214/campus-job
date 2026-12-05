package com.placement.service;

import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PasswordResetTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Periodically removes expired and consumed password-reset and OTP tokens while retaining
 * recent records long enough to preserve hourly rate-limit windows.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TokenCleanupService {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final MobileOtpTokenRepository mobileOtpTokenRepository;

    @Value("${app.tokens.cleanup-retention-hours:2}")
    private long retentionHours;

    @Scheduled(fixedDelayString = "${app.tokens.cleanup-interval-ms:3600000}")
    @Transactional
    public void cleanupExpiredTokens() {
        LocalDateTime now = LocalDateTime.now();
        long safeHours = Math.max(2L, retentionHours);
        LocalDateTime cutoff = now.minusHours(safeHours);

        int deletedReset = passwordResetTokenRepository.deleteExpiredOrUsedBefore(cutoff);
        int deletedOtp = mobileOtpTokenRepository.deleteStaleTokens(cutoff, now);

        if (deletedReset > 0 || deletedOtp > 0) {
            log.info("Token cleanup removed {} stale password-reset token(s) and {} stale OTP token(s).",
                    deletedReset, deletedOtp);
        }
    }
}
