package com.example.ratelimiter;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

public final class InstrumentedRateLimiter implements RateLimiter {

    private static final RateLimiterMetricsSnapshot EMPTY_SNAPSHOT =
            new RateLimiterMetricsSnapshot(0, 0, 0, Duration.ZERO);

    private final RateLimiter delegate;
    private final Metrics globalMetrics = new Metrics();
    private final ConcurrentHashMap<String, Metrics> metricsByKey = new ConcurrentHashMap<>();

    public InstrumentedRateLimiter(RateLimiter delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    @Override
    public boolean tryAcquire(String key) {
        Objects.requireNonNull(key, "key");
        boolean allowed = delegate.tryAcquire(key);
        Metrics keyMetrics = metricsByKey.computeIfAbsent(key, ignored -> new Metrics());
        if (allowed) {
            globalMetrics.recordAllowed();
            keyMetrics.recordAllowed();
            return true;
        }

        long retryAfterNanos = Math.max(0L, delegate.retryAfter(key).toNanos());
        globalMetrics.recordRejected(retryAfterNanos);
        keyMetrics.recordRejected(retryAfterNanos);
        return false;
    }

    @Override
    public long remainingPermits(String key) {
        return delegate.remainingPermits(key);
    }

    @Override
    public Duration retryAfter(String key) {
        return delegate.retryAfter(key);
    }

    public RateLimiterMetricsSnapshot globalMetrics() {
        return globalMetrics.snapshot();
    }

    public RateLimiterMetricsSnapshot metricsFor(String key) {
        Objects.requireNonNull(key, "key");
        Metrics metrics = metricsByKey.get(key);
        return metrics == null ? EMPTY_SNAPSHOT : metrics.snapshot();
    }

    private static final class Metrics {
        private final LongAdder allowedRequests = new LongAdder();
        private final LongAdder rejectedRequests = new LongAdder();
        private final LongAdder rejectedRetryAfterNanos = new LongAdder();

        private void recordAllowed() {
            allowedRequests.increment();
        }

        private void recordRejected(long retryAfterNanos) {
            rejectedRequests.increment();
            rejectedRetryAfterNanos.add(retryAfterNanos);
        }

        private RateLimiterMetricsSnapshot snapshot() {
            long allowed = allowedRequests.sum();
            long rejected = rejectedRequests.sum();
            long total = allowed + rejected;
            Duration averageRetryAfter =
                    rejected == 0
                            ? Duration.ZERO
                            : Duration.ofNanos(rejectedRetryAfterNanos.sum() / rejected);
            return new RateLimiterMetricsSnapshot(total, allowed, rejected, averageRetryAfter);
        }
    }
}
