package com.sourceadmin.utilities;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimiterTest {

    @Test
    void enforcesCooldownPerKeyAndSupportsRemoval() {
        RateLimiter<String> limiter = new RateLimiter<>(60_000L);

        assertTrue(limiter.tryAcquire("player-a"));
        assertFalse(limiter.tryAcquire("player-a"));
        assertTrue(limiter.tryAcquire("player-b"));

        limiter.remove("player-a");
        assertTrue(limiter.tryAcquire("player-a"));
    }

    @Test
    void clearResetsEveryKey() {
        RateLimiter<Integer> limiter = new RateLimiter<>(60_000L);
        assertTrue(limiter.tryAcquire(1));
        assertTrue(limiter.tryAcquire(2));

        limiter.clear();

        assertTrue(limiter.tryAcquire(1));
        assertTrue(limiter.tryAcquire(2));
    }

    @Test
    void extremelyLargeCooldownDoesNotOverflowIntoNoCooldown() {
        RateLimiter<String> limiter = new RateLimiter<>(Long.MAX_VALUE);
        assertTrue(limiter.tryAcquire("key"));
        assertFalse(limiter.tryAcquire("key"));
    }

    @Test
    void cleanupKeepsActiveCooldownsAndRemovesExpiredEntries() {
        RateLimiter<String> limiter = new RateLimiter<>(60_000L);
        assertTrue(limiter.tryAcquire("active"));
        assertEquals(0, limiter.cleanup());
        assertFalse(limiter.tryAcquire("active"));

        limiter.setCooldownMillis(0L);
        assertEquals(1, limiter.cleanup());
        assertTrue(limiter.tryAcquire("active"));
    }

    @Test
    void zeroCooldownAllowsImmediateRepeatedAttempts() {
        RateLimiter<String> limiter = new RateLimiter<>(0L);
        assertTrue(limiter.tryAcquire("key"));
        assertTrue(limiter.tryAcquire("key"));
    }
}
