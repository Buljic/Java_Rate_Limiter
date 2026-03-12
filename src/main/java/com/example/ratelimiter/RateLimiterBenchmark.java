package com.example.ratelimiter;

import java.time.Duration;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class RateLimiterBenchmark {

    private static final int THREAD_COUNT = 32;
    private static final int ATTEMPTS_PER_THREAD = 20_000;
    private static final int WARMUP_ATTEMPTS_PER_THREAD = 2_000;

    private RateLimiterBenchmark() {}

    public static void main(String[] args) throws InterruptedException {
        Scenario[] scenarios = {
            new Scenario(
                    "Hot key / saturated",
                    new RateLimiterConfig(100, Duration.ofSeconds(10)),
                    (threadIndex, attempt) -> "shared-key"),
            new Scenario(
                    "Striped / 256 keys",
                    new RateLimiterConfig(1_000, Duration.ofSeconds(10)),
                    (threadIndex, attempt) -> "key-" + ((threadIndex * ATTEMPTS_PER_THREAD + attempt) % 256))
        };

        System.out.println("Java Rate Limiter Benchmark");
        System.out.println("32 virtual threads, fixed attempt count, dependency-free harness");
        System.out.println();
        System.out.printf(
                "%-22s %-16s %-10s %-10s %-10s %-14s%n",
                "Scenario", "Implementation", "Ops", "Allowed", "Rejected", "Throughput");
        System.out.println(
                "--------------------------------------------------------------------------------");

        for (Scenario scenario : scenarios) {
            warmUp(() -> new TokenBucketRateLimiter(scenario.config()), scenario.keyStrategy());
            warmUp(() -> new SlidingWindowRateLimiter(scenario.config()), scenario.keyStrategy());

            BenchmarkResult tokenBucketResult =
                    runBenchmark(
                            () -> new TokenBucketRateLimiter(scenario.config()),
                            scenario.keyStrategy(),
                            ATTEMPTS_PER_THREAD);
            BenchmarkResult slidingWindowResult =
                    runBenchmark(
                            () -> new SlidingWindowRateLimiter(scenario.config()),
                            scenario.keyStrategy(),
                            ATTEMPTS_PER_THREAD);

            printResult(scenario.name(), "TokenBucket", tokenBucketResult);
            printResult(scenario.name(), "SlidingWindow", slidingWindowResult);
        }

        System.out.println();
        System.out.println("This is a simple harness, not a JMH benchmark.");
        System.out.println("Use it to compare contention patterns and algorithm cost, not absolute JVM-level truth.");
    }

    private static void warmUp(Supplier<RateLimiter> limiterFactory, BiFunction<Integer, Integer, String> keyStrategy)
            throws InterruptedException {
        runBenchmark(limiterFactory, keyStrategy, WARMUP_ATTEMPTS_PER_THREAD);
    }

    private static BenchmarkResult runBenchmark(
            Supplier<RateLimiter> limiterFactory,
            BiFunction<Integer, Integer, String> keyStrategy,
            int attemptsPerThread)
            throws InterruptedException {
        RateLimiter limiter = limiterFactory.get();
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch endGate = new CountDownLatch(THREAD_COUNT);
        AtomicInteger allowed = new AtomicInteger();
        int totalOperations = THREAD_COUNT * attemptsPerThread;

        for (int threadIndex = 0; threadIndex < THREAD_COUNT; threadIndex++) {
            int workerIndex = threadIndex;
            Thread.startVirtualThread(() -> {
                try {
                    startGate.await();
                    for (int attempt = 0; attempt < attemptsPerThread; attempt++) {
                        if (limiter.tryAcquire(keyStrategy.apply(workerIndex, attempt))) {
                            allowed.incrementAndGet();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    endGate.countDown();
                }
            });
        }

        long startNanos = System.nanoTime();
        startGate.countDown();
        if (!endGate.await(30, TimeUnit.SECONDS)) {
            throw new IllegalStateException("benchmark did not finish within 30 seconds");
        }
        long elapsedNanos = System.nanoTime() - startNanos;
        int allowedCount = allowed.get();

        return new BenchmarkResult(
                totalOperations,
                allowedCount,
                totalOperations - allowedCount,
                elapsedNanos);
    }

    private static void printResult(String scenario, String implementation, BenchmarkResult result) {
        double throughput = result.totalOperations() / (result.elapsedNanos() / 1_000_000_000.0d);
        System.out.printf(
                "%-22s %-16s %-10d %-10d %-10d %-14.0f ops/s%n",
                scenario,
                implementation,
                result.totalOperations(),
                result.allowedOperations(),
                result.rejectedOperations(),
                throughput);
    }

    private record Scenario(
            String name,
            RateLimiterConfig config,
            BiFunction<Integer, Integer, String> keyStrategy) {}

    private record BenchmarkResult(
            int totalOperations,
            int allowedOperations,
            int rejectedOperations,
            long elapsedNanos) {}
}
