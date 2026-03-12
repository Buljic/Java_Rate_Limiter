# Java Rate Limiter

Thread-safe, zero-dependency rate limiter library for Java 25.

## Algorithms

- Token Bucket keeps a per-key bucket of tokens that refills over time. It is a good fit when short bursts are acceptable as long as the long-term rate stays bounded.
- Sliding Window stores request timestamps per key and evicts expired entries on access. It is a better fit when you need a strict cap inside each rolling time window.

## Usage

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

## Thread Safety

Both implementations keep per-key state in a `ConcurrentHashMap` and guard each key with its own `ReentrantLock`. That avoids a global lock, so unrelated callers do not block each other.

## Retry Hints

`retryAfter(key)` returns a best-effort wait duration for the next permit. That is useful for `429 Too Many Requests` responses and also makes the difference between token bucket and sliding window visible in the demo.

## Metrics Wrapper

Wrap any limiter with `InstrumentedRateLimiter` to collect counters without changing the algorithm implementation:

```java
RateLimiter rawLimiter =
        new TokenBucketRateLimiter(new RateLimiterConfig(10, Duration.ofSeconds(1)));
InstrumentedRateLimiter limiter = new InstrumentedRateLimiter(rawLimiter);

limiter.tryAcquire("user-123");
RateLimiterMetricsSnapshot snapshot = limiter.globalMetrics();
```

The snapshot includes total requests, allowed requests, rejected requests, and average observed `retryAfter` for rejected attempts.

## Trade-offs

| Aspect | Token Bucket | Sliding Window |
| --- | --- | --- |
| Memory | O(1) per key | O(n) per key within the current window |
| Precision | Approximate, burst-friendly | Exact count inside the rolling window |
| Best fit | API throttling, smoothing traffic spikes | Strict quotas, billing, or hard caps |

## Tests

Run the full test suite with:

```bash
mvn test
```

The tests cover:

- permit exhaustion and refill behavior
- separate state per caller key
- timestamp eviction for sliding windows
- concurrent access with shared and independent keys

## Demo

Run the comparison demo with:

```bash
mvn -q -DskipTests package
java -cp target/classes com.example.ratelimiter.RateLimiterComparisonDemo
```

It drives both implementations with the same bursty traffic pattern and prints a side-by-side table with remaining permits and `retryAfter` hints. At the end it also prints collected metrics for both implementations. The interesting part is that token bucket starts allowing requests again before the full second passes, while sliding window keeps rejecting until older timestamps actually expire.

## Benchmark

Run the simple benchmark harness with:

```bash
mvn -q -DskipTests package
java -cp target/classes com.example.ratelimiter.RateLimiterBenchmark
```

It compares the implementations under two patterns:

- one hot key with heavy contention and fast saturation
- 256 striped keys with much lower lock contention

The output is useful for discussing how per-key locking behaves and why sliding window pays a higher bookkeeping cost than token bucket. It is intentionally not JMH-based, so treat it as an engineering comparison tool rather than a precise microbenchmark.
