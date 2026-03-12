package com.example.ratelimiter;

import java.time.Duration;

public final class RateLimiterComparisonDemo {

    private RateLimiterComparisonDemo() {}

    public static void main(String[] args) throws InterruptedException {
        InstrumentedRateLimiter tokenBucket =
                new InstrumentedRateLimiter(
                        new TokenBucketRateLimiter(new RateLimiterConfig(5, Duration.ofSeconds(1))));
        InstrumentedRateLimiter slidingWindow =
                new InstrumentedRateLimiter(
                        new SlidingWindowRateLimiter(
                                new RateLimiterConfig(5, Duration.ofSeconds(1))));

        String key = "demo-user";
        long startNanos = System.nanoTime();
        int[] delaysMillis = {0, 0, 0, 0, 0, 250, 250, 250, 250, 250};

        System.out.println("Java Rate Limiter Comparison Demo");
        System.out.println("Pattern: 5-request burst, then 1 request every 250ms");
        System.out.println();
        System.out.printf(
                "%-10s %-12s %-13s %-12s %-14s %-13s %-12s%n",
                "Elapsed",
                "TokenBucket",
                "TB Retry",
                "TB Left",
                "SlidingWindow",
                "SW Retry",
                "SW Left");
        System.out.println(
                "--------------------------------------------------------------------------------");

        for (int delayMillis : delaysMillis) {
            if (delayMillis > 0) {
                Thread.sleep(delayMillis);
            }

            boolean tokenBucketAllowed = tokenBucket.tryAcquire(key);
            long tokenBucketRemaining = tokenBucket.remainingPermits(key);
            Duration tokenBucketRetryAfter = tokenBucket.retryAfter(key);
            boolean slidingWindowAllowed = slidingWindow.tryAcquire(key);
            long slidingWindowRemaining = slidingWindow.remainingPermits(key);
            Duration slidingWindowRetryAfter = slidingWindow.retryAfter(key);
            long elapsedMillis = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();

            System.out.printf(
                    "%-10d %-12s %-13s %-12d %-14s %-13s %-12d%n",
                    elapsedMillis,
                    decision(tokenBucketAllowed),
                    retryLabel(tokenBucketRetryAfter),
                    tokenBucketRemaining,
                    decision(slidingWindowAllowed),
                    retryLabel(slidingWindowRetryAfter),
                    slidingWindowRemaining);
        }

        System.out.println();
        System.out.println("Notice how token bucket recovers gradually between bursts,");
        System.out.println("while sliding window stays strict until old requests leave the window.");
        System.out.println("The retry column makes the next-allowed moment explicit.");
        System.out.println();
        printMetrics("TokenBucket", tokenBucket.globalMetrics());
        printMetrics("SlidingWindow", slidingWindow.globalMetrics());
    }

    private static String decision(boolean allowed) {
        return allowed ? "ALLOW" : "REJECT";
    }

    private static String retryLabel(Duration retryAfter) {
        return retryAfter.isZero() ? "now" : retryAfter.toMillis() + "ms";
    }

    private static void printMetrics(String name, RateLimiterMetricsSnapshot snapshot) {
        System.out.printf(
                "%s metrics: allowed=%d rejected=%d avgRejectedRetry=%s%n",
                name,
                snapshot.allowedRequests(),
                snapshot.rejectedRequests(),
                retryLabel(snapshot.averageRejectedRetryAfter()));
    }
}
