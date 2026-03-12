package com.example.ratelimiter;

import java.time.Duration;

public interface RateLimiter {

    /**
     * Attempt to acquire a permit for the given key.
     * Returns true if the request is allowed, false if rate-limited.
     */
    boolean tryAcquire(String key);

    /**
     * Returns how many permits are remaining for the given key.
     */
    long remainingPermits(String key);

    /**
     * Returns how long the caller should wait before the next permit is likely available.
     * Duration.ZERO means a permit is available now.
     */
    Duration retryAfter(String key);
}
