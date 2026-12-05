package com.placement.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Tracks failed login attempts (per email) and registration attempts (per identifier)
 * in bounded, auto-expiring in-memory maps so stale entries cannot grow heap unboundedly
 * and accounts are never permanently locked out.
 */
@Service
public class LoginAttemptService {

    private static final int DEFAULT_MAX_CACHE_ENTRIES = 10_000;

    private final int maxAttempts;
    private final long lockoutWindowMillis;
    private final int maxRegistrationsPerWindow;
    private final long registrationWindowMillis;
    private final int maxCacheEntries;

    private final Map<String, AttemptEntry> attempts = new ConcurrentHashMap<>();
    private final Map<String, RegistrationEntry> registrationCounts = new ConcurrentHashMap<>();

    public LoginAttemptService(
            int maxAttempts,
            long lockoutMinutes,
            int maxRegistrationsPerWindow,
            long registrationWindowMinutes) {
        this(maxAttempts, lockoutMinutes, maxRegistrationsPerWindow, registrationWindowMinutes, DEFAULT_MAX_CACHE_ENTRIES);
    }

    @Autowired
    public LoginAttemptService(
            @Value("${app.login.max-attempts:5}") int maxAttempts,
            @Value("${app.login.lockout-minutes:15}") long lockoutMinutes,
            @Value("${app.registration.max-per-window:3}") int maxRegistrationsPerWindow,
            @Value("${app.registration.window-minutes:60}") long registrationWindowMinutes,
            @Value("${app.rate-limit.max-cache-entries:10000}") int maxCacheEntries) {
        this.maxAttempts = maxAttempts;
        this.lockoutWindowMillis = TimeUnit.MINUTES.toMillis(lockoutMinutes);
        this.maxRegistrationsPerWindow = maxRegistrationsPerWindow;
        this.registrationWindowMillis = TimeUnit.MINUTES.toMillis(registrationWindowMinutes);
        this.maxCacheEntries = Math.max(100, maxCacheEntries);
    }

    public boolean isLocked(String username) {
        String key = normalize(username);
        if (key.isEmpty()) {
            return false;
        }
        AttemptEntry entry = attempts.get(key);
        if (entry == null) {
            return false;
        }
        long now = Instant.now().toEpochMilli();
        synchronized (entry) {
            if (entry.unlockAt > 0 && now < entry.unlockAt) {
                return true;
            }
            if (entry.unlockAt > 0 && now >= entry.unlockAt) {
                attempts.remove(key, entry);
                return false;
            }
            return false;
        }
    }

    public long getLockoutRemainingSeconds(String username) {
        String key = normalize(username);
        if (key.isEmpty()) {
            return 0L;
        }
        AttemptEntry entry = attempts.get(key);
        if (entry == null) {
            return 0L;
        }
        long now = Instant.now().toEpochMilli();
        synchronized (entry) {
            if (entry.unlockAt > now) {
                return Math.max(1L, (entry.unlockAt - now + 999L) / 1000L);
            }
            return 0L;
        }
    }

    public boolean onFailedAttempt(String username) {
        String key = normalize(username);
        if (key.isEmpty()) {
            return false;
        }
        long now = Instant.now().toEpochMilli();
        ensureCapacity(attempts, now);
        AttemptEntry entry = attempts.computeIfAbsent(key, k -> new AttemptEntry(now + lockoutWindowMillis));
        synchronized (entry) {
            if (entry.unlockAt > 0 && now >= entry.unlockAt) {
                entry.failures = 0;
                entry.unlockAt = 0;
            }
            entry.failures += 1;
            entry.expiresAt = now + lockoutWindowMillis;
            if (entry.failures >= maxAttempts) {
                entry.unlockAt = now + lockoutWindowMillis;
                return true;
            }
            return false;
        }
    }

    public void onSuccessfulLogin(String username) {
        String key = normalize(username);
        if (!key.isEmpty()) {
            attempts.remove(key);
        }
    }

    public boolean isRegistrationAllowed(String key) {
        String normalizedKey = normalize(key);
        if (normalizedKey.isEmpty()) {
            return true;
        }
        long now = Instant.now().toEpochMilli();
        ensureCapacity(registrationCounts, now);
        RegistrationEntry entry = registrationCounts.computeIfAbsent(normalizedKey, k -> new RegistrationEntry(now));
        synchronized (entry) {
            if (entry.windowStart + registrationWindowMillis <= now) {
                entry.count = 0;
                entry.windowStart = now;
                entry.expiresAt = now + registrationWindowMillis;
            }
            if (entry.count < maxRegistrationsPerWindow) {
                entry.count += 1;
                return true;
            }
            return false;
        }
    }

    public long getRegistrationRetryAfterSeconds(String key) {
        String normalizedKey = normalize(key);
        RegistrationEntry entry = registrationCounts.get(normalizedKey);
        if (entry == null) {
            return Math.max(1L, registrationWindowMillis / 1000L);
        }
        long now = Instant.now().toEpochMilli();
        synchronized (entry) {
            long remainingMs = (entry.windowStart + registrationWindowMillis) - now;
            return Math.max(1L, (remainingMs + 999L) / 1000L);
        }
    }

    @Scheduled(fixedDelayString = "${app.rate-limit.cleanup-interval-ms:300000}")
    public void purgeExpiredEntries() {
        long now = Instant.now().toEpochMilli();
        attempts.entrySet().removeIf(e -> e.getValue().expiresAt <= now);
        registrationCounts.entrySet().removeIf(e -> e.getValue().expiresAt <= now);
    }

    public void resetAll() {
        attempts.clear();
        registrationCounts.clear();
    }

    int getTrackedAttemptCount() {
        return attempts.size();
    }

    int getTrackedRegistrationCount() {
        return registrationCounts.size();
    }

    private <T extends ExpirableEntry> void ensureCapacity(Map<String, T> map, long now) {
        if (map.size() < maxCacheEntries) {
            return;
        }
        // First purge expired entries
        Iterator<Map.Entry<String, T>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expiresAt <= now) {
                it.remove();
            }
        }
        // If still at capacity, evict earliest-expiring entry to preserve strict bound
        if (map.size() >= maxCacheEntries) {
            String oldestKey = null;
            long oldestExpiry = Long.MAX_VALUE;
            for (Map.Entry<String, T> entry : map.entrySet()) {
                long exp = entry.getValue().expiresAt;
                if (exp < oldestExpiry) {
                    oldestExpiry = exp;
                    oldestKey = entry.getKey();
                }
            }
            if (oldestKey != null) {
                map.remove(oldestKey);
            }
        }
    }

    private String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }

    private abstract static class ExpirableEntry {
        volatile long expiresAt;
    }

    private static final class AttemptEntry extends ExpirableEntry {
        int failures;
        long unlockAt;

        AttemptEntry(long expiresAt) {
            this.expiresAt = expiresAt;
        }
    }

    private final class RegistrationEntry extends ExpirableEntry {
        int count;
        long windowStart;

        RegistrationEntry(long now) {
            this.windowStart = now;
            this.expiresAt = now + registrationWindowMillis;
        }
    }
}
