package com.placement.service;

import com.placement.entity.MobileOtpToken;
import com.placement.entity.PhoneOtpLock;
import com.placement.entity.SmsDailyUsage;
import com.placement.entity.SmsOutboxMessage;
import com.placement.exception.RateLimitExceededException;
import com.placement.exception.ServiceUnavailableException;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PhoneOtpLockRepository;
import com.placement.repository.SmsDailyUsageRepository;
import com.placement.repository.SmsOutboxMessageRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Coordinates cross-instance OTP serialization, persistent global daily SMS quota,
 * encrypted transactional outbox persistence, and out-of-transaction external SMS dispatch.
 *
 * <p>External provider HTTP calls execute strictly outside database transactions and row
 * locks so slow provider I/O never pins HikariCP connections, and ambiguous timeouts are
 * recorded as {@link SmsOutboxMessage.OutboxStatus#AMBIGUOUS} without silently dropping
 * the OTP token or refunding uncertain spend.</p>
 */
@Service
@Slf4j
public class OtpDispatchCoordinator {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PhoneOtpLockRepository phoneOtpLockRepository;
    private final MobileOtpTokenRepository mobileOtpTokenRepository;
    private final SmsDailyUsageRepository smsDailyUsageRepository;
    private final SmsOutboxMessageRepository smsOutboxMessageRepository;
    private final SmsService smsService;
    private final SmsPayloadEncryptor payloadEncryptor;
    private final TransactionTemplate requiresNewTx;
    private final Clock clock;

    @Autowired
    public OtpDispatchCoordinator(
            PhoneOtpLockRepository phoneOtpLockRepository,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            SmsDailyUsageRepository smsDailyUsageRepository,
            SmsOutboxMessageRepository smsOutboxMessageRepository,
            SmsService smsService,
            SmsPayloadEncryptor payloadEncryptor,
            PlatformTransactionManager transactionManager
    ) {
        this(
                phoneOtpLockRepository,
                mobileOtpTokenRepository,
                smsDailyUsageRepository,
                smsOutboxMessageRepository,
                smsService,
                payloadEncryptor,
                transactionManager,
                Clock.systemDefaultZone()
        );
    }

    OtpDispatchCoordinator(
            PhoneOtpLockRepository phoneOtpLockRepository,
            MobileOtpTokenRepository mobileOtpTokenRepository,
            SmsDailyUsageRepository smsDailyUsageRepository,
            SmsOutboxMessageRepository smsOutboxMessageRepository,
            SmsService smsService,
            SmsPayloadEncryptor payloadEncryptor,
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this.phoneOtpLockRepository = phoneOtpLockRepository;
        this.mobileOtpTokenRepository = mobileOtpTokenRepository;
        this.smsDailyUsageRepository = smsDailyUsageRepository;
        this.smsOutboxMessageRepository = smsOutboxMessageRepository;
        this.smsService = smsService;
        this.payloadEncryptor = payloadEncryptor;
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.requiresNewTx = template;
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public record OtpPolicy(
            int otpTtlMinutes,
            int otpCooldownSeconds,
            int otpMaxRequestsPerHour,
            int otpMaxResends,
            int dailySmsLimit
    ) {
    }

    private record StagedOutboxDispatch(
            Long outboxId,
            Long otpTokenId,
            String phoneNumber,
            LocalDate quotaDate
    ) {
    }

    public String issueAndDispatchOtp(
            String normalizedPhone,
            String purpose,
            Long targetUserId,
            OtpPolicy policy,
            BiFunction<String, String, String> otpHasher
    ) {
        if (policy.dailySmsLimit() <= 0) {
            throw new ServiceUnavailableException("Mobile OTP service is currently unavailable.");
        }

        ZonedDateTime nowUtc = ZonedDateTime.now(clock).withZoneSameInstant(ZoneOffset.UTC);
        LocalDate quotaDate = nowUtc.toLocalDate();

        // Pre-flight idempotent seed rows in isolated REQUIRES_NEW transactions so concurrent
        // PK conflicts never taint the main transactional Hibernate session.
        ensurePhoneLockRowExists(normalizedPhone);
        ensureDailyUsageRowExists(quotaDate);

        // Transaction 1 (microsecond local DB work only — ZERO HTTP calls):
        // Locks the phone anchor row across replicas, checks cooldown/hourly/resend caps,
        // reserves global UTC-day quota, persists hashed OTP + AES-256-GCM outbox message.
        StagedOutboxDispatch staged = requiresNewTx.execute(status -> {
            LocalDateTime now = LocalDateTime.now(clock);

            phoneOtpLockRepository.findByPhoneNumberForUpdate(normalizedPhone)
                    .orElseThrow(() -> new IllegalStateException("Phone lock row missing"));

            List<MobileOtpToken> activeTokens = mobileOtpTokenRepository.findActiveByPhoneNumberForUpdate(normalizedPhone);
            MobileOtpToken latestActive = (activeTokens != null && !activeTokens.isEmpty()) ? activeTokens.get(0) : null;
            MobileOtpToken latestAny = mobileOtpTokenRepository.findTopByPhoneNumberOrderByCreatedAtDescIdDesc(normalizedPhone)
                    .orElse(null);

            LocalDateTime mostRecentCreatedAt = latestCreatedAt(latestActive, latestAny);
            if (mostRecentCreatedAt != null) {
                LocalDateTime cooldownEnd = mostRecentCreatedAt.plusSeconds(policy.otpCooldownSeconds());
                if (cooldownEnd.isAfter(now)) {
                    long secondsLeft = Math.max(1L, Duration.between(now, cooldownEnd).toSeconds() + 1);
                    throw new RateLimitExceededException(
                            "Please wait " + secondsLeft + " seconds before requesting another OTP.",
                            secondsLeft
                    );
                }
            }

            LocalDateTime oneHourAgo = now.minusHours(1);
            long requestsInLastHour = mobileOtpTokenRepository.countByPhoneNumberAndCreatedAtAfter(normalizedPhone, oneHourAgo);
            if (requestsInLastHour >= policy.otpMaxRequestsPerHour()) {
                throw new RateLimitExceededException(
                        "Too many OTP requests for this phone number. Please try again later.",
                        3600L
                );
            }

            int nextResendCount = 0;
            if (latestActive != null && !latestActive.isUsed()
                    && latestActive.getExpiry() != null && latestActive.getExpiry().isAfter(now)) {
                nextResendCount = latestActive.getResendCount() + 1;
                if (nextResendCount > policy.otpMaxResends()) {
                    long retryAfter = Math.max(60L, Duration.between(now, latestActive.getExpiry()).toSeconds() + 1);
                    throw new RateLimitExceededException(
                            "Maximum OTP resend limit reached. Please try again later.",
                            retryAfter
                    );
                }
            }

            int reserved = smsDailyUsageRepository.incrementIfBelowLimit(quotaDate, policy.dailySmsLimit());
            if (reserved != 1) {
                long secondsToMidnight = Math.max(
                        60L,
                        Duration.between(nowUtc, quotaDate.plusDays(1).atStartOfDay(ZoneOffset.UTC)).toSeconds()
                );
                throw new RateLimitExceededException(
                        "Daily SMS verification limit reached. Please try again later.",
                        secondsToMidnight
                );
            }

            int numericOtp = 100000 + SECURE_RANDOM.nextInt(900000);
            String otpString = String.valueOf(numericOtp);
            String messageText = "Your Campus Job verification code is " + otpString
                    + ". Valid for " + policy.otpTtlMinutes() + " minutes.";

            MobileOtpToken token = MobileOtpToken.builder()
                    .phoneNumber(normalizedPhone)
                    .userId(targetUserId)
                    .purpose(purpose)
                    .otpHash(otpHasher.apply(normalizedPhone, otpString))
                    .expiry(now.plusMinutes(policy.otpTtlMinutes()))
                    .attempts(0)
                    .resendCount(nextResendCount)
                    .used(false)
                    .createdAt(now)
                    .build();
            MobileOtpToken savedToken = mobileOtpTokenRepository.saveAndFlush(token);

            SmsOutboxMessage outbox = SmsOutboxMessage.builder()
                    .phoneNumber(normalizedPhone)
                    .encryptedPayload(payloadEncryptor.encrypt(messageText))
                    .status(SmsOutboxMessage.OutboxStatus.PENDING)
                    .attemptCount(0)
                    .usageQuotaDate(quotaDate)
                    .otpTokenId(savedToken.getId())
                    .createdAt(now)
                    .build();
            SmsOutboxMessage savedOutbox = smsOutboxMessageRepository.saveAndFlush(outbox);

            return new StagedOutboxDispatch(
                    savedOutbox.getId(),
                    savedToken.getId(),
                    normalizedPhone,
                    quotaDate
            );
        });

        // Step 2: Dispatch claimed outbox item OUTSIDE any DB transaction or DB lock.
        return dispatchClaimedOutbox(staged);
    }

    private String dispatchClaimedOutbox(StagedOutboxDispatch staged) {
        String messageText = requiresNewTx.execute(status -> {
            LocalDateTime now = LocalDateTime.now(clock);
            int claimed = smsOutboxMessageRepository.claimPendingForDispatch(staged.outboxId(), now);
            if (claimed != 1) {
                throw new IllegalStateException("Outbox message already claimed");
            }
            SmsOutboxMessage outbox = smsOutboxMessageRepository.findById(staged.outboxId())
                    .orElseThrow(() -> new IllegalStateException("Outbox message not found"));
            return payloadEncryptor.decrypt(outbox.getEncryptedPayload());
        });

        SmsDeliveryStatus deliveryStatus;
        try {
            SmsDeliveryStatus detailed = smsService.sendOtpDetailed(staged.phoneNumber(), messageText);
            if (detailed == null) {
                detailed = smsService.sendOtp(staged.phoneNumber(), messageText)
                        ? SmsDeliveryStatus.SENT
                        : SmsDeliveryStatus.FAILED;
            }
            deliveryStatus = detailed;
        } catch (RuntimeException ex) {
            log.warn("SMS provider threw unexpected exception during dispatch [outboxId={}]: {}",
                    staged.outboxId(), ex.getClass().getSimpleName());
            deliveryStatus = SmsDeliveryStatus.FAILED;
        }

        if (deliveryStatus == SmsDeliveryStatus.SENT) {
            requiresNewTx.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                smsOutboxMessageRepository.updateDeliveryOutcome(
                        staged.outboxId(), SmsOutboxMessage.OutboxStatus.SENT, null, now, now);
                mobileOtpTokenRepository.invalidateOtherActiveTokensForPhone(staged.phoneNumber(), staged.otpTokenId());
            });
            return "OTP has been sent to your mobile number.";
        }

        if (deliveryStatus == SmsDeliveryStatus.AMBIGUOUS) {
            // Request may have reached Twilio before timeout: preserve token for verification
            // and keep quota consumed (fail closed against double-sending or overspending).
            requiresNewTx.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                smsOutboxMessageRepository.updateDeliveryOutcome(
                        staged.outboxId(),
                        SmsOutboxMessage.OutboxStatus.AMBIGUOUS,
                        "Provider response timed out or was ambiguous",
                        now,
                        null
                );
                mobileOtpTokenRepository.invalidateOtherActiveTokensForPhone(staged.phoneNumber(), staged.otpTokenId());
            });
            throw new ServiceUnavailableException(
                    "Verification code delivery could not be confirmed due to a network timeout. "
                            + "If you receive the SMS, you can enter it below or retry after cooldown."
            );
        }

        // Definitive pre-delivery failure: delete unused OTP token, refund quota strictly for quotaDate.
        requiresNewTx.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now(clock);
            smsOutboxMessageRepository.updateDeliveryOutcome(
                    staged.outboxId(),
                    SmsOutboxMessage.OutboxStatus.FAILED,
                    "Provider declined or was unavailable",
                    now,
                    null
            );
            mobileOtpTokenRepository.findById(staged.otpTokenId())
                    .ifPresent(t -> {
                        if (!t.isUsed()) {
                            mobileOtpTokenRepository.deleteById(staged.otpTokenId());
                        }
                    });
            smsDailyUsageRepository.decrementIfPositive(staged.quotaDate());
        });
        throw new ServiceUnavailableException("Unable to dispatch verification code right now. Please try again later.");
    }

    private void ensurePhoneLockRowExists(String normalizedPhone) {
        if (phoneOtpLockRepository.existsById(normalizedPhone)) {
            return;
        }
        try {
            requiresNewTx.executeWithoutResult(status -> {
                if (!phoneOtpLockRepository.existsById(normalizedPhone)) {
                    phoneOtpLockRepository.saveAndFlush(new PhoneOtpLock(normalizedPhone));
                }
            });
        } catch (DataIntegrityViolationException ignored) {
            // Peer replica inserted the lock row concurrently.
        }
    }

    private void ensureDailyUsageRowExists(LocalDate usageDate) {
        if (smsDailyUsageRepository.existsById(usageDate)) {
            return;
        }
        try {
            requiresNewTx.executeWithoutResult(status -> {
                if (!smsDailyUsageRepository.existsById(usageDate)) {
                    smsDailyUsageRepository.saveAndFlush(new SmsDailyUsage(usageDate, 0));
                }
            });
        } catch (DataIntegrityViolationException ignored) {
            // Peer replica inserted the UTC-date row concurrently at midnight rollover.
        }
    }

    private static LocalDateTime latestCreatedAt(MobileOtpToken a, MobileOtpToken b) {
        LocalDateTime t1 = a != null ? a.getCreatedAt() : null;
        LocalDateTime t2 = b != null ? b.getCreatedAt() : null;
        if (t1 == null) return t2;
        if (t2 == null) return t1;
        return t1.isAfter(t2) ? t1 : t2;
    }
}
