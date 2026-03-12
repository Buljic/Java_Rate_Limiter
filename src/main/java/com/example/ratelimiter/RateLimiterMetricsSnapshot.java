package com.example.ratelimiter;

import java.time.Duration;

public record RateLimiterMetricsSnapshot(
        long totalRequests,
        long allowedRequests,
        long rejectedRequests,
        Duration averageRejectedRetryAfter) {}
