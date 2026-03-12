package com.example.ratelimiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.Deque;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SlidingWindowRateLimiterTest {

    @Test
    void allowsRequestsUpToMaxPermits() {
        SlidingWindowRateLimiter limiter =
                new SlidingWindowRateLimiter(new RateLimiterConfig(5, Duration.ofSeconds(1)));

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.tryAcquire("user-123"));
        }

        assertFalse(limiter.tryAcquire("user-123"));
        assertEquals(0L, limiter.remainingPermits("user-123"));
    }

    @Test
    void allowsRequestsAfterWindowExpires() throws InterruptedException {
        SlidingWindowRateLimiter limiter =
                new SlidingWindowRateLimiter(new RateLimiterConfig(3, Duration.ofMillis(200)));

        for (int i = 0; i < 3; i++) {
            assertTrue(limiter.tryAcquire("user-123"));
        }

        assertFalse(limiter.tryAcquire("user-123"));

        Thread.sleep(250);

        assertTrue(limiter.tryAcquire("user-123"));
    }

    @Test
    void separateKeysHaveSeparateWindows() {
        SlidingWindowRateLimiter limiter =
                new SlidingWindowRateLimiter(new RateLimiterConfig(5, Duration.ofSeconds(1)));

        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.tryAcquire("user-A"));
        }

        assertFalse(limiter.tryAcquire("user-A"));
        assertTrue(limiter.tryAcquire("user-B"));
    }

    @Test
    void evictsOldTimestamps() throws ReflectiveOperationException, InterruptedException {
        SlidingWindowRateLimiter limiter =
                new SlidingWindowRateLimiter(new RateLimiterConfig(2, Duration.ofMillis(200)));

        assertTrue(limiter.tryAcquire("user-123"));
        assertTrue(limiter.tryAcquire("user-123"));
        assertFalse(limiter.tryAcquire("user-123"));

        Thread.sleep(250);

        assertTrue(limiter.tryAcquire("user-123"));
        assertTrue(limiter.tryAcquire("user-123"));
        assertFalse(limiter.tryAcquire("user-123"));
        assertEquals(2, timestampCount(limiter, "user-123"));
    }

    @Test
    void strictCountWithinWindow() throws InterruptedException {
        SlidingWindowRateLimiter limiter =
                new SlidingWindowRateLimiter(new RateLimiterConfig(3, Duration.ofMillis(500)));

        assertTrue(limiter.tryAcquire("user-123"));
        Thread.sleep(100);
        assertTrue(limiter.tryAcquire("user-123"));
        Thread.sleep(100);
        assertTrue(limiter.tryAcquire("user-123"));
        Thread.sleep(100);
        assertFalse(limiter.tryAcquire("user-123"));

        Thread.sleep(220);

        assertTrue(limiter.tryAcquire("user-123"));
    }

    @Test
    void retryAfterMatchesWindowExpiry() throws InterruptedException {
        SlidingWindowRateLimiter limiter =
                new SlidingWindowRateLimiter(new RateLimiterConfig(3, Duration.ofMillis(300)));

        assertTrue(limiter.tryAcquire("user-123"));
        assertTrue(limiter.tryAcquire("user-123"));
        assertTrue(limiter.tryAcquire("user-123"));

        Duration retryAfter = limiter.retryAfter("user-123");
        assertTrue(retryAfter.toNanos() > 0);
        assertTrue(retryAfter.compareTo(Duration.ofMillis(300)) <= 0);

        Thread.sleep(320);

        assertEquals(Duration.ZERO, limiter.retryAfter("user-123"));
    }

    private int timestampCount(SlidingWindowRateLimiter limiter, String key)
            throws ReflectiveOperationException {
        Field windowsField = SlidingWindowRateLimiter.class.getDeclaredField("windows");
        windowsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Object> windows = (Map<String, Object>) windowsField.get(limiter);

        Object window = windows.get(key);
        Field timestampsField = window.getClass().getDeclaredField("timestamps");
        timestampsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Deque<Long> timestamps = (Deque<Long>) timestampsField.get(window);
        return timestamps.size();
    }
}
