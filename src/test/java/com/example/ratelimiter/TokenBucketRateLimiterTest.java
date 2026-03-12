package com.example.ratelimiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class TokenBucketRateLimiterTest {

    @Test
    void allowsRequestsUpToMaxPermits() {
        TokenBucketRateLimiter limiter =
                new TokenBucketRateLimiter(new RateLimiterConfig(5, Duration.ofSeconds(1)));

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.tryAcquire("user-123"));
        }

        assertFalse(limiter.tryAcquire("user-123"));
        assertEquals(0L, limiter.remainingPermits("user-123"));
    }

    @Test
    void refillsTokensAfterTime() throws InterruptedException {
        TokenBucketRateLimiter limiter =
                new TokenBucketRateLimiter(new RateLimiterConfig(2, Duration.ofMillis(200)));

        assertTrue(limiter.tryAcquire("user-123"));
        assertTrue(limiter.tryAcquire("user-123"));
        assertFalse(limiter.tryAcquire("user-123"));

        Thread.sleep(250);

        assertTrue(limiter.tryAcquire("user-123"));
    }

    @Test
    void separateKeysHaveSeparateBuckets() {
        TokenBucketRateLimiter limiter =
                new TokenBucketRateLimiter(new RateLimiterConfig(5, Duration.ofSeconds(1)));

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.tryAcquire("user-A"));
        }

        assertFalse(limiter.tryAcquire("user-A"));
        assertTrue(limiter.tryAcquire("user-B"));
    }

    @Test
    void partialRefill() throws InterruptedException {
        TokenBucketRateLimiter limiter =
                new TokenBucketRateLimiter(new RateLimiterConfig(10, Duration.ofSeconds(1)));

        for (int i = 0; i < 10; i++) {
            assertTrue(limiter.tryAcquire("user-123"));
        }

        assertFalse(limiter.tryAcquire("user-123"));

        Thread.sleep(120);

        assertTrue(limiter.tryAcquire("user-123"));
        assertFalse(limiter.tryAcquire("user-123"));
    }

    @Test
    void doesNotExceedMaxPermits() throws InterruptedException {
        TokenBucketRateLimiter limiter =
                new TokenBucketRateLimiter(new RateLimiterConfig(5, Duration.ofMillis(100)));

        Thread.sleep(1_000);

        assertEquals(5L, limiter.remainingPermits("user-123"));
    }

    @Test
    void retryAfterReflectsPartialRecovery() throws InterruptedException {
        TokenBucketRateLimiter limiter =
                new TokenBucketRateLimiter(new RateLimiterConfig(2, Duration.ofMillis(200)));

        assertTrue(limiter.tryAcquire("user-123"));
        assertTrue(limiter.tryAcquire("user-123"));

        Duration retryAfter = limiter.retryAfter("user-123");
        assertTrue(retryAfter.toNanos() > 0);
        assertTrue(retryAfter.compareTo(Duration.ofMillis(100)) <= 0);

        Thread.sleep(120);

        assertEquals(Duration.ZERO, limiter.retryAfter("user-123"));
    }
}
