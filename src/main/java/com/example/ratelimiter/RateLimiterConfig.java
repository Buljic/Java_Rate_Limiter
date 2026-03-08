package com.example.ratelimiter;

import java.time.Duration;

public record RateLimiterConfig(long maxPermits, Duration window) {

    public RateLimiterConfig {
        if (maxPermits <= 0) {
            throw new IllegalArgumentException("maxPermits must be > 0");
        }
        if (window == null || window.isNegative() || window.isZero()) {
            throw new IllegalArgumentException("window must be positive");
        }
    }
}
