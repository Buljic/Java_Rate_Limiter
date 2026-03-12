package com.example.ratelimiter;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public final class SlidingWindowRateLimiter implements RateLimiter {

    private final long maxPermits;
    private final long windowNanos;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(RateLimiterConfig config) {
        Objects.requireNonNull(config, "config");
        this.maxPermits = config.maxPermits();
        this.windowNanos = config.window().toNanos();
    }

    @Override
    public boolean tryAcquire(String key) {
        Window window = windowFor(key);
        window.lock.lock();
        try {
            long nowNanos = System.nanoTime();
            evictExpired(window, nowNanos);
            if (window.timestamps.size() >= maxPermits) {
                return false;
            }
            window.timestamps.addLast(nowNanos);
            return true;
        } finally {
            window.lock.unlock();
        }
    }

    @Override
    public long remainingPermits(String key) {
        Window window = windowFor(key);
        window.lock.lock();
        try {
            evictExpired(window, System.nanoTime());
            return maxPermits - window.timestamps.size();
        } finally {
            window.lock.unlock();
        }
    }

    @Override
    public Duration retryAfter(String key) {
        Window window = windowFor(key);
        window.lock.lock();
        try {
            long nowNanos = System.nanoTime();
            evictExpired(window, nowNanos);
            if (window.timestamps.size() < maxPermits) {
                return Duration.ZERO;
            }

            long oldestTimestamp = window.timestamps.peekFirst();
            long nanosUntilPermit = Math.max(0L, windowNanos - (nowNanos - oldestTimestamp));
            return Duration.ofNanos(nanosUntilPermit);
        } finally {
            window.lock.unlock();
        }
    }

    private Window windowFor(String key) {
        Objects.requireNonNull(key, "key");
        return windows.computeIfAbsent(key, ignored -> new Window());
    }

    private void evictExpired(Window window, long nowNanos) {
        long cutoff = nowNanos - windowNanos;
        while (!window.timestamps.isEmpty() && window.timestamps.peekFirst() < cutoff) {
            window.timestamps.pollFirst();
        }
    }

    private static final class Window {
        private final Deque<Long> timestamps = new ArrayDeque<>();
        private final ReentrantLock lock = new ReentrantLock();
    }
}
