package com.example.ratelimiter;

import java.time.Duration;

public final class RateLimiterComparisonDemo {

    private RateLimiterComparisonDemo() {}

    public static void main(String[] args) throws InterruptedException {
        RateLimiter tokenBucket =
                new TokenBucketRateLimiter(new RateLimiterConfig(5, Duration.ofSeconds(1)));
        RateLimiter slidingWindow =
                new SlidingWindowRateLimiter(new RateLimiterConfig(5, Duration.ofSeconds(1)));

        String key = "demo-user";
        long startNanos = System.nanoTime();
        int[] delaysMillis = {0, 0, 0, 0, 0, 250, 250, 250, 250, 250};

        System.out.println("Java Rate Limiter Comparison Demo");
        System.out.println("Pattern: 5-request burst, then 1 request every 250ms");
        System.out.println();
        System.out.printf(
                "%-10s %-14s %-13s %-16s %-13s%n",
                "Elapsed", "TokenBucket", "TB Remaining", "SlidingWindow", "SW Remaining");
        System.out.println("---------------------------------------------------------------------");

        for (int delayMillis : delaysMillis) {
            if (delayMillis > 0) {
                Thread.sleep(delayMillis);
            }

            boolean tokenBucketAllowed = tokenBucket.tryAcquire(key);
            long tokenBucketRemaining = tokenBucket.remainingPermits(key);
            boolean slidingWindowAllowed = slidingWindow.tryAcquire(key);
            long slidingWindowRemaining = slidingWindow.remainingPermits(key);
            long elapsedMillis = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();

            System.out.printf(
                    "%-10d %-14s %-13d %-16s %-13d%n",
                    elapsedMillis,
                    decision(tokenBucketAllowed),
                    tokenBucketRemaining,
                    decision(slidingWindowAllowed),
                    slidingWindowRemaining);
        }

        System.out.println();
        System.out.println("Notice how token bucket recovers gradually between bursts,");
        System.out.println("while sliding window stays strict until old requests leave the window.");
    }

    private static String decision(boolean allowed) {
        return allowed ? "ALLOW" : "REJECT";
    }
}
