package com.example.ratelimiter;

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
}
