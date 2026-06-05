package com.securechat.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Rate limiter for brute-force protection.
 * Uses ConcurrentHashMap for thread-safe tracking.
 *
 * Per spec §5.7:
 * - Max 5 login attempts per username per 15 minutes → lock account
 * - Max 10 registration attempts per IP per hour
 * - Max 100 messages per user per minute
 */
public class RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

    // Login: max 5 per username per 15 minutes
    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final long LOGIN_WINDOW_MS = 15 * 60 * 1000L;

    // Registration: max 10 per IP per hour
    private static final int MAX_REGISTER_ATTEMPTS = 10;
    private static final long REGISTER_WINDOW_MS = 60 * 60 * 1000L;

    // Messages: max 100 per user per minute
    private static final int MAX_MESSAGES_PER_MINUTE = 100;
    private static final long MESSAGE_WINDOW_MS = 60 * 1000L;

    private final ConcurrentHashMap<String, RateLimitEntry> loginAttempts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, RateLimitEntry> registrationAttempts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, RateLimitEntry> messageAttempts = new ConcurrentHashMap<>();

    /**
     * Checks if a login attempt is allowed for the given username.
     */
    public boolean allowLogin(String username, String ip) {
        String key = username + ":" + ip;
        return checkAndIncrement(loginAttempts, key, MAX_LOGIN_ATTEMPTS, LOGIN_WINDOW_MS);
    }

    /**
     * Checks if a registration attempt is allowed from the given IP.
     */
    public boolean allowRegistration(String ip) {
        return checkAndIncrement(registrationAttempts, ip, MAX_REGISTER_ATTEMPTS, REGISTER_WINDOW_MS);
    }

    /**
     * Checks if a message send is allowed for the given user.
     */
    public boolean allowMessage(String userId) {
        return checkAndIncrement(messageAttempts, userId, MAX_MESSAGES_PER_MINUTE, MESSAGE_WINDOW_MS);
    }

    /**
     * Thread-safe rate limit check with automatic window expiry.
     */
    private boolean checkAndIncrement(ConcurrentHashMap<String, RateLimitEntry> map,
                                       String key, int maxAttempts, long windowMs) {
        long now = System.currentTimeMillis();

        RateLimitEntry entry = map.compute(key, (k, existing) -> {
            if (existing == null || (now - existing.windowStart) > windowMs) {
                // New window
                return new RateLimitEntry(now, 1);
            }
            existing.count.incrementAndGet();
            return existing;
        });

        boolean allowed = entry.count.get() <= maxAttempts;
        if (!allowed) {
            log.warn("Rate limit exceeded for key: {} ({} attempts in window)",
                    key.contains(":") ? key.split(":")[0] + ":***" : "***",
                    entry.count.get());
        }
        return allowed;
    }

    /**
     * Entry tracking attempt count within a time window.
     */
    private static class RateLimitEntry {
        final long windowStart;
        final AtomicInteger count;

        RateLimitEntry(long windowStart, int initialCount) {
            this.windowStart = windowStart;
            this.count = new AtomicInteger(initialCount);
        }
    }
}
