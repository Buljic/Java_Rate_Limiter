# Java Rate Limiter

A thread-safe, zero-dependency rate limiter library for Java 25. No Spring, no frameworks, just the two algorithms and the concurrency around them.

The library offers two implementations behind one interface. Token bucket keeps a per-key bucket of tokens that refills over time, so it is a good fit when short bursts are acceptable as long as the long-term rate stays bounded. Sliding window stores the request timestamps per key and evicts expired ones on access, which gives you a strict cap inside each rolling time window at the cost of more memory per key. A small comparison of the two:

| Aspect | Token Bucket | Sliding Window |
| --- | --- | --- |
| Memory | O(1) per key | O(n) per key within the current window |
| Precision | Approximate, burst-friendly | Exact count inside the rolling window |
| Best fit | API throttling, smoothing traffic spikes | Strict quotas, billing, or hard caps |

Basic usage:

```java
import com.example.ratelimiter.RateLimiter;
import com.example.ratelimiter.RateLimiterConfig;
import com.example.ratelimiter.TokenBucketRateLimiter;

import java.time.Duration;

RateLimiter limiter =
        new TokenBucketRateLimiter(new RateLimiterConfig(10, Duration.ofSeconds(1)));

if (limiter.tryAcquire("user-123")) {
    // allow request
} else {
    Duration retryAfter = limiter.retryAfter("user-123");
    // reject request, for example send Retry-After based on retryAfter
}
```

Both implementations keep per-key state in a ConcurrentHashMap and guard each key with its own ReentrantLock. There is no global lock, so callers with different keys never block each other. The time base is System.nanoTime() so the rate math is not affected by wall-clock adjustments.

retryAfter(key) returns a best-effort wait duration until the next permit is likely available. It is useful for 429 responses, and it also makes the behavioral difference between the two algorithms visible when you drive them with the same traffic.

There is also an InstrumentedRateLimiter wrapper that collects counters around any implementation without touching the algorithm code:

```java
RateLimiter rawLimiter =
        new TokenBucketRateLimiter(new RateLimiterConfig(10, Duration.ofSeconds(1)));
InstrumentedRateLimiter limiter = new InstrumentedRateLimiter(rawLimiter);

limiter.tryAcquire("user-123");
RateLimiterMetricsSnapshot snapshot = limiter.globalMetrics();
```

The snapshot carries total requests, allowed requests, rejected requests, and the average observed retryAfter for rejected attempts.

## Tests, demo and benchmark

Run the test suite with mvn test. It covers permit exhaustion and refill behavior, separate state per caller key, timestamp eviction for sliding windows, and concurrent access with both shared and independent keys.

The comparison demo shows both implementations under the same bursty traffic pattern and prints a side-by-side table of remaining permits and retryAfter hints, finishing with the collected metrics. The interesting part is visible in the output: token bucket starts allowing requests again before the full second passes, while sliding window keeps rejecting until older timestamps actually expire.

```bash
mvn -q -DskipTests package
java -cp target/classes com.example.ratelimiter.RateLimiterComparisonDemo
```

The benchmark harness compares the implementations under two patterns: one hot key with heavy contention and fast saturation, and 256 striped keys with much lower lock contention. It is intentionally not JMH-based, so treat it as an engineering comparison tool rather than a precise microbenchmark.

```bash
mvn -q -DskipTests package
java -cp target/classes com.example.ratelimiter.RateLimiterBenchmark
```

## What is not done

- No distributed limiter, state is purely in-process per JVM.
- No persistence or export of metrics, the instrumented wrapper only keeps in-memory counters.
- No config file or builder, the RateLimiterConfig record is the whole configuration surface.
