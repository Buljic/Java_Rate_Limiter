package com.example.ratelimiter;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public final class TokenBucketRateLimiter implements RateLimiter {

    private final long maxPermits;
    private final double refillRatePerNano;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public TokenBucketRateLimiter(RateLimiterConfig config) {
        Objects.requireNonNull(config, "config");
        this.maxPermits = config.maxPermits();
        this.refillRatePerNano = (double) config.maxPermits() / config.window().toNanos();
    }

    @Override
    public boolean tryAcquire(String key) {
        Bucket bucket = bucketFor(key);
        bucket.lock.lock();
        try {
            refill(bucket, System.nanoTime());
            if (bucket.tokens < 1.0d) {
                return false;
            }
            bucket.tokens -= 1.0d;
            return true;
        } finally {
            bucket.lock.unlock();
        }
    }

    @Override
    public long remainingPermits(String key) {
        Bucket bucket = bucketFor(key);
        bucket.lock.lock();
        try {
            refill(bucket, System.nanoTime());
            return (long) bucket.tokens;
        } finally {
            bucket.lock.unlock();
        }
    }

    @Override
    public Duration retryAfter(String key) {
        Bucket bucket = bucketFor(key);
        bucket.lock.lock();
        try {
            refill(bucket, System.nanoTime());
            if (bucket.tokens >= 1.0d) {
                return Duration.ZERO;
            }

            long nanosUntilNextPermit =
                    (long) Math.ceil((1.0d - bucket.tokens) / refillRatePerNano);
            return Duration.ofNanos(Math.max(0L, nanosUntilNextPermit));
        } finally {
            bucket.lock.unlock();
        }
    }

    private Bucket bucketFor(String key) {
        Objects.requireNonNull(key, "key");
        return buckets.computeIfAbsent(key, ignored -> new Bucket(maxPermits));
    }

    private void refill(Bucket bucket, long nowNanos) {
        long elapsedNanos = nowNanos - bucket.lastRefillNanos;
        if (elapsedNanos <= 0L) {
            return;
        }

        double refilledTokens = elapsedNanos * refillRatePerNano;
        bucket.tokens = Math.min(maxPermits, bucket.tokens + refilledTokens);
        bucket.lastRefillNanos = nowNanos;
    }

    private static final class Bucket {
        private final ReentrantLock lock = new ReentrantLock();
        private double tokens;
        private long lastRefillNanos;

        private Bucket(long initialTokens) {
            this.tokens = initialTokens;
            this.lastRefillNanos = System.nanoTime();
        }
    }
}
