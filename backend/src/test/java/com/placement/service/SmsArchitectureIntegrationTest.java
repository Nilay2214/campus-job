package com.placement.service;

import com.placement.entity.MobileOtpToken;
import com.placement.entity.SmsDailyUsage;
import com.placement.entity.SmsOutboxMessage;
import com.placement.exception.RateLimitExceededException;
import com.placement.exception.ServiceUnavailableException;
import com.placement.repository.MobileOtpTokenRepository;
import com.placement.repository.PhoneOtpLockRepository;
import com.placement.repository.SmsDailyUsageRepository;
import com.placement.repository.SmsOutboxMessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SpringBootTest
class SmsArchitectureIntegrationTest {

    private static final AtomicLong SEQ = new AtomicLong(400_000_000L);
    private static final Pattern OTP_PATTERN = Pattern.compile("(\\d{6})");

    @Autowired
    private AuthService authService;

    @Autowired
    private PhoneOtpLockRepository phoneOtpLockRepository;

    @Autowired
    private MobileOtpTokenRepository mobileOtpTokenRepository;

    @Autowired
    private SmsDailyUsageRepository smsDailyUsageRepository;

    @Autowired
    private SmsOutboxMessageRepository smsOutboxMessageRepository;

    @Autowired
    private SmsPayloadEncryptor payloadEncryptor;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockBean
    private SmsService smsService;

    @MockBean
    private JavaMailSender mailSender;

    @BeforeEach
    void resetState() {
        smsOutboxMessageRepository.deleteAll();
        mobileOtpTokenRepository.deleteAll();
        smsDailyUsageRepository.deleteAll();
        phoneOtpLockRepository.deleteAll();

        AuthService targetAuthService = AopTestUtils.getTargetObject(authService);
        ReflectionTestUtils.setField(targetAuthService, "dailySmsLimit", 100);
        ReflectionTestUtils.setField(targetAuthService, "allowedCountryCodes", "+91");
        reset(smsService);
    }

    private String nextPhone() {
        return "+919" + String.format("%09d", SEQ.getAndIncrement() % 1_000_000_000L);
    }

    private OtpDispatchCoordinator newCoordinatorWithClock(Clock clock) {
        return new OtpDispatchCoordinator(
                phoneOtpLockRepository,
                mobileOtpTokenRepository,
                smsDailyUsageRepository,
                smsOutboxMessageRepository,
                smsService,
                payloadEncryptor,
                transactionManager,
                clock
        );
    }

    @Test
    void persistentDailyQuotaAndOutboxEncryption_surviveNewCoordinatorInstance_andDispatchOutsideDbTransaction() {
        LocalDate fixedDay = LocalDate.of(2026, 12, 6);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-06T18:00:00Z"), ZoneOffset.UTC);

        OtpDispatchCoordinator instanceA = newCoordinatorWithClock(fixedClock);
        OtpDispatchCoordinator instanceB = newCoordinatorWithClock(fixedClock);

        AtomicBoolean txActiveDuringHttpCall = new AtomicBoolean(true);
        AtomicReference<String> deliveredMsg = new AtomicReference<>();

        when(smsService.sendOtpDetailed(anyString(), anyString())).thenAnswer(inv -> {
            // Must execute OUTSIDE any open DB transaction (no HikariCP connection pinned during HTTP)
            txActiveDuringHttpCall.set(TransactionSynchronizationManager.isActualTransactionActive());
            deliveredMsg.set(inv.getArgument(1));
            return SmsDeliveryStatus.SENT;
        });

        String phone1 = nextPhone();
        OtpDispatchCoordinator.OtpPolicy policy = new OtpDispatchCoordinator.OtpPolicy(5, 60, 5, 3, 1);
        AuthService targetAuthService = AopTestUtils.getTargetObject(authService);

        instanceA.issueAndDispatchOtp(phone1, MobileOtpToken.PURPOSE_LOGIN, null, policy, targetAuthService::hmacSha256Otp);

        assertFalse(txActiveDuringHttpCall.get(),
                "External SMS dispatch must execute outside open database transactions");

        MobileOtpToken savedToken = mobileOtpTokenRepository
                .findTopByPhoneNumberOrderByCreatedAtDescIdDesc(phone1).orElseThrow();
        SmsOutboxMessage outbox = smsOutboxMessageRepository
                .findTopByOtpTokenIdOrderByIdDesc(savedToken.getId()).orElseThrow();

        Matcher m = OTP_PATTERN.matcher(deliveredMsg.get());
        assertTrue(m.find());
        String rawOtp = m.group(1);

        assertTrue(outbox.getEncryptedPayload().startsWith("v1:"), "Outbox payload must be AES-GCM encrypted");
        assertFalse(outbox.getEncryptedPayload().contains(rawOtp), "Plaintext OTP must never be stored in outbox");
        assertEquals(deliveredMsg.get(), payloadEncryptor.decrypt(outbox.getEncryptedPayload()));
        assertEquals(SmsOutboxMessage.OutboxStatus.SENT, outbox.getStatus());

        // Simulated restart / second replica (instance B) shares the same persistent DB quota = 1
        SmsDailyUsage usage = smsDailyUsageRepository.findById(fixedDay).orElseThrow();
        assertEquals(1, usage.getSentCount());

        String phone2 = nextPhone();
        assertThrows(RateLimitExceededException.class, () ->
                instanceB.issueAndDispatchOtp(phone2, MobileOtpToken.PURPOSE_LOGIN, null, policy,
                        targetAuthService::hmacSha256Otp));
    }

    @Test
    void crossInstanceDbPhoneLock_serializesConcurrentFirstRequestsAcrossSeparateCoordinators() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-06T19:00:00Z"), ZoneOffset.UTC);
        OtpDispatchCoordinator replica1 = newCoordinatorWithClock(clock);
        OtpDispatchCoordinator replica2 = newCoordinatorWithClock(clock);
        AuthService targetAuthService = AopTestUtils.getTargetObject(authService);
        OtpDispatchCoordinator.OtpPolicy policy = new OtpDispatchCoordinator.OtpPolicy(5, 60, 5, 3, 10);

        String sharedPhone = nextPhone();
        when(smsService.sendOtpDetailed(eq(sharedPhone), anyString())).thenReturn(SmsDeliveryStatus.SENT);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<String> task1 = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            try {
                replica1.issueAndDispatchOtp(sharedPhone, MobileOtpToken.PURPOSE_LOGIN, null, policy,
                        targetAuthService::hmacSha256Otp);
                return "OK";
            } catch (RateLimitExceededException ex) {
                return "429";
            }
        };

        Callable<String> task2 = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            try {
                replica2.issueAndDispatchOtp(sharedPhone, MobileOtpToken.PURPOSE_LOGIN, null, policy,
                        targetAuthService::hmacSha256Otp);
                return "OK";
            } catch (RateLimitExceededException ex) {
                return "429";
            }
        };

        Future<String> f1 = pool.submit(task1);
        Future<String> f2 = pool.submit(task2);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        List<String> results = List.of(f1.get(10, TimeUnit.SECONDS), f2.get(10, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(1, results.stream().filter("OK"::equals).count(), "Exactly one replica may dispatch");
        assertEquals(1, results.stream().filter("429"::equals).count(), "Peer replica must observe committed cooldown");
        verify(smsService, times(1)).sendOtpDetailed(eq(sharedPhone), anyString());
    }

    @Test
    void ambiguousTimeoutPreservesTokenAndConsumedQuota_andMidnightFailureDoesNotDecrementNextDay() throws Exception {
        AtomicReference<Instant> nowRef = new AtomicReference<>(Instant.parse("2026-12-06T23:59:59Z"));
        Clock mutableClock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return nowRef.get(); }
        };

        OtpDispatchCoordinator coordinator = newCoordinatorWithClock(mutableClock);
        AuthService targetAuthService = AopTestUtils.getTargetObject(authService);
        OtpDispatchCoordinator.OtpPolicy limitOnePolicy = new OtpDispatchCoordinator.OtpPolicy(5, 60, 5, 3, 1);

        // 1. Ambiguous timeout on day D keeps OTP token usable and keeps daily quota consumed
        String timeoutPhone = nextPhone();
        AtomicReference<String> timedOutSms = new AtomicReference<>();
        when(smsService.sendOtpDetailed(eq(timeoutPhone), anyString())).thenAnswer(inv -> {
            timedOutSms.set(inv.getArgument(1));
            return SmsDeliveryStatus.AMBIGUOUS;
        });

        assertThrows(ServiceUnavailableException.class, () ->
                coordinator.issueAndDispatchOtp(timeoutPhone, MobileOtpToken.PURPOSE_LOGIN, null, limitOnePolicy,
                        targetAuthService::hmacSha256Otp));

        MobileOtpToken preservedToken = mobileOtpTokenRepository
                .findTopByPhoneNumberOrderByCreatedAtDescIdDesc(timeoutPhone).orElseThrow();
        assertFalse(preservedToken.isUsed(), "Ambiguous timeout must preserve OTP token in case SMS arrived");
        SmsOutboxMessage ambiguousOutbox = smsOutboxMessageRepository
                .findTopByOtpTokenIdOrderByIdDesc(preservedToken.getId()).orElseThrow();
        assertEquals(SmsOutboxMessage.OutboxStatus.AMBIGUOUS, ambiguousOutbox.getStatus());
        assertEquals(1, smsDailyUsageRepository.findById(LocalDate.of(2026, 12, 6)).orElseThrow().getSentCount());

        // Quota=1 on day D is exhausted (ambiguous spend was NOT refunded)
        assertThrows(RateLimitExceededException.class, () ->
                coordinator.issueAndDispatchOtp(nextPhone(), MobileOtpToken.PURPOSE_LOGIN, null, limitOnePolicy,
                        targetAuthService::hmacSha256Otp));

        // 2. Day D failure after UTC midnight refunds day D only without touching day D+1
        OtpDispatchCoordinator.OtpPolicy limitTwoPolicy = new OtpDispatchCoordinator.OtpPolicy(5, 60, 5, 3, 2);
        String dayDFailPhone = nextPhone();
        String dayDSuccessPhone = nextPhone();
        CountDownLatch inFlight = new CountDownLatch(1);
        CountDownLatch proceedFail = new CountDownLatch(1);

        when(smsService.sendOtpDetailed(eq(dayDFailPhone), anyString())).thenAnswer(inv -> {
            inFlight.countDown();
            assertTrue(proceedFail.await(5, TimeUnit.SECONDS));
            return SmsDeliveryStatus.FAILED;
        });
        when(smsService.sendOtpDetailed(eq(dayDSuccessPhone), anyString())).thenReturn(SmsDeliveryStatus.SENT);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<?> dayDFuture = pool.submit(() ->
                assertThrows(ServiceUnavailableException.class, () ->
                        coordinator.issueAndDispatchOtp(dayDFailPhone, MobileOtpToken.PURPOSE_LOGIN, null, limitTwoPolicy,
                                targetAuthService::hmacSha256Otp)));

        assertTrue(inFlight.await(5, TimeUnit.SECONDS));
        assertEquals(2, smsDailyUsageRepository.findById(LocalDate.of(2026, 12, 6)).orElseThrow().getSentCount());

        // Roll across UTC midnight to D+1 and consume 1 slot on D+1
        nowRef.set(Instant.parse("2026-12-07T00:00:02Z"));
        coordinator.issueAndDispatchOtp(dayDSuccessPhone, MobileOtpToken.PURPOSE_LOGIN, null, limitTwoPolicy,
                targetAuthService::hmacSha256Otp);
        assertEquals(1, smsDailyUsageRepository.findById(LocalDate.of(2026, 12, 7)).orElseThrow().getSentCount());

        // Day D definitive failure refunds day D (2 -> 1) and NEVER decrements day D+1 (remains 1)
        proceedFail.countDown();
        dayDFuture.get(5, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertEquals(1, smsDailyUsageRepository.findById(LocalDate.of(2026, 12, 6)).orElseThrow().getSentCount());
        assertEquals(1, smsDailyUsageRepository.findById(LocalDate.of(2026, 12, 7)).orElseThrow().getSentCount());
        assertTrue(mobileOtpTokenRepository.findTopByPhoneNumberOrderByCreatedAtDescIdDesc(dayDFailPhone).isEmpty());
    }
}
