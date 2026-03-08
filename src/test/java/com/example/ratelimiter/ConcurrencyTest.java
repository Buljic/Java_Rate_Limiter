package com.example.ratelimiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class ConcurrencyTest {

    @Test
    void tokenBucketConcurrentAccessDoesNotExceedMaxPermits() throws InterruptedException {
        assertConcurrentAccessDoesNotExceedMaxPermits(
                () -> new TokenBucketRateLimiter(
                        new RateLimiterConfig(100, Duration.ofSeconds(10))));
    }

    @Test
    void slidingWindowConcurrentAccessDoesNotExceedMaxPermits() throws InterruptedException {
        assertConcurrentAccessDoesNotExceedMaxPermits(
                () -> new SlidingWindowRateLimiter(
                        new RateLimiterConfig(100, Duration.ofSeconds(10))));
    }

    @Test
    void tokenBucketConcurrentAccessWithDifferentKeys() throws InterruptedException {
        assertConcurrentAccessWithDifferentKeys(
                () -> new TokenBucketRateLimiter(
                        new RateLimiterConfig(10, Duration.ofSeconds(10))));
    }

    @Test
    void slidingWindowConcurrentAccessWithDifferentKeys() throws InterruptedException {
        assertConcurrentAccessWithDifferentKeys(
                () -> new SlidingWindowRateLimiter(
                        new RateLimiterConfig(10, Duration.ofSeconds(10))));
    }

    private void assertConcurrentAccessDoesNotExceedMaxPermits(Supplier<RateLimiter> limiterFactory)
            throws InterruptedException {
        RateLimiter limiter = limiterFactory.get();
        int threadCount = 20;
        int attemptsPerThread = 10;
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch endGate = new CountDownLatch(threadCount);
        AtomicInteger totalAllowed = new AtomicInteger();

        for (int i = 0; i < threadCount; i++) {
            Thread.startVirtualThread(() -> {
                try {
                    startGate.await();
                    for (int j = 0; j < attemptsPerThread; j++) {
                        if (limiter.tryAcquire("shared-key")) {
                            totalAllowed.incrementAndGet();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    endGate.countDown();
                }
            });
        }

        startGate.countDown();

        assertTrue(endGate.await(5, TimeUnit.SECONDS));
        assertEquals(100, totalAllowed.get());
    }

    private void assertConcurrentAccessWithDifferentKeys(Supplier<RateLimiter> limiterFactory)
            throws InterruptedException {
        RateLimiter limiter = limiterFactory.get();
        int threadCount = 10;
        int attemptsPerThread = 10;
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch endGate = new CountDownLatch(threadCount);
        AtomicInteger totalAllowed = new AtomicInteger();

        for (int i = 0; i < threadCount; i++) {
            String key = "user-" + i;
            Thread.startVirtualThread(() -> {
                try {
                    startGate.await();
                    for (int j = 0; j < attemptsPerThread; j++) {
                        if (limiter.tryAcquire(key)) {
                            totalAllowed.incrementAndGet();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    endGate.countDown();
                }
            });
        }

        startGate.countDown();

        assertTrue(endGate.await(5, TimeUnit.SECONDS));
        assertEquals(100, totalAllowed.get());
    }
}
