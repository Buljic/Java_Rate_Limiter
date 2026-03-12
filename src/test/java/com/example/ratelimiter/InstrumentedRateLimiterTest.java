package com.example.ratelimiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class InstrumentedRateLimiterTest {

    @Test
    void tracksGlobalMetrics() {
        InstrumentedRateLimiter limiter =
                new InstrumentedRateLimiter(
                        new TokenBucketRateLimiter(
                                new RateLimiterConfig(1, Duration.ofSeconds(1))));

        assertTrue(limiter.tryAcquire("user-123"));
        assertFalse(limiter.tryAcquire("user-123"));

        RateLimiterMetricsSnapshot snapshot = limiter.globalMetrics();

        assertEquals(2, snapshot.totalRequests());
        assertEquals(1, snapshot.allowedRequests());
        assertEquals(1, snapshot.rejectedRequests());
        assertTrue(snapshot.averageRejectedRetryAfter().toNanos() > 0);
    }

    @Test
    void tracksPerKeyMetricsSeparately() {
        InstrumentedRateLimiter limiter =
                new InstrumentedRateLimiter(
                        new SlidingWindowRateLimiter(
                                new RateLimiterConfig(1, Duration.ofSeconds(1))));

        assertTrue(limiter.tryAcquire("user-A"));
        assertFalse(limiter.tryAcquire("user-A"));
        assertTrue(limiter.tryAcquire("user-B"));

        RateLimiterMetricsSnapshot userA = limiter.metricsFor("user-A");
        RateLimiterMetricsSnapshot userB = limiter.metricsFor("user-B");

        assertEquals(2, userA.totalRequests());
        assertEquals(1, userA.allowedRequests());
        assertEquals(1, userA.rejectedRequests());
        assertTrue(userA.averageRejectedRetryAfter().toNanos() > 0);

        assertEquals(1, userB.totalRequests());
        assertEquals(1, userB.allowedRequests());
        assertEquals(0, userB.rejectedRequests());
        assertEquals(Duration.ZERO, userB.averageRejectedRetryAfter());
    }
}
