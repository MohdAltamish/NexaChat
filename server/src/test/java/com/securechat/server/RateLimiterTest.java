package com.securechat.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class RateLimiterTest {

    @Test
    public void testRateLimiterAllowLogin() {
        RateLimiter rateLimiter = new RateLimiter();
        String username = "testuser";
        String ip = "192.168.1.1";

        // First 5 attempts should be allowed
        for (int i = 0; i < 5; i++) {
            assertTrue(rateLimiter.allowLogin(username, ip), "Attempt " + (i + 1) + " should be allowed");
        }

        // 6th attempt should be blocked
        assertFalse(rateLimiter.allowLogin(username, ip), "6th attempt should be blocked");
    }

    @Test
    public void testRateLimiterAllowRegistration() {
        RateLimiter rateLimiter = new RateLimiter();
        String ip = "192.168.1.1";

        // First 10 attempts allowed
        for (int i = 0; i < 10; i++) {
            assertTrue(rateLimiter.allowRegistration(ip), "Attempt " + (i + 1) + " should be allowed");
        }

        // 11th attempt blocked
        assertFalse(rateLimiter.allowRegistration(ip), "11th attempt should be blocked");
    }

    @Test
    public void testRateLimiterAllowMessage() {
        RateLimiter rateLimiter = new RateLimiter();
        String userId = "user123";

        // First 100 attempts allowed
        for (int i = 0; i < 100; i++) {
            assertTrue(rateLimiter.allowMessage(userId), "Attempt " + (i + 1) + " should be allowed");
        }

        // 101st attempt blocked
        assertFalse(rateLimiter.allowMessage(userId), "101st attempt should be blocked");
    }
}
