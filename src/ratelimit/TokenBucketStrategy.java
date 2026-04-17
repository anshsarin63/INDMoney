package ratelimit;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Token Bucket rate limiting strategy.
 * 
 * <p>
 * <b>Algorithm:</b> Each client gets a "bucket" that holds up to
 * {@code capacity}
 * tokens. Tokens are consumed on each request (1 token per request). The bucket
 * refills at a steady rate of {@code refillRatePerSecond} tokens/sec.
 * </p>
 */
public class TokenBucketStrategy implements RateLimitStrategy {

    /**
     * Represents a single client's token bucket.
     */
    private static class Bucket {
        double tokens;
        long lastRefillTimestampMs;

        Bucket(double initialTokens) {
            this.tokens = initialTokens;
            this.lastRefillTimestampMs = System.currentTimeMillis();
        }
    }

    private final int capacity;
    private final double refillRatePerSecond;
    private final ConcurrentHashMap<String, Bucket> buckets;

    /**
     * Constructs a TokenBucketStrategy.
     *
     * @param capacity            max tokens per bucket (burst size)
     * @param refillRatePerSecond tokens added per second
     */
    public TokenBucketStrategy(int capacity, double refillRatePerSecond) {
        if (capacity <= 0)
            throw new IllegalArgumentException("capacity must be positive");
        if (refillRatePerSecond <= 0)
            throw new IllegalArgumentException("refillRate must be positive");
        this.capacity = capacity;
        this.refillRatePerSecond = refillRatePerSecond;
        this.buckets = new ConcurrentHashMap<>();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean tryAcquire(String clientId) {
        Bucket bucket = buckets.computeIfAbsent(clientId, k -> new Bucket(capacity));

        synchronized (bucket) {
            refill(bucket);

            if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0;
                return true; // Request allowed
            }
            return false; // Rate limited
        }
    }

    /**
     * Refills the bucket based on elapsed time since last refill.
     */
    private void refill(Bucket bucket) {
        long now = System.currentTimeMillis();
        long elapsedMs = now - bucket.lastRefillTimestampMs;

        if (elapsedMs > 0) {
            double tokensToAdd = elapsedMs * (refillRatePerSecond / 1000.0);
            bucket.tokens = Math.min(capacity, bucket.tokens + tokensToAdd);
            bucket.lastRefillTimestampMs = now;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getName() {
        return String.format("TokenBucket(capacity=%d, refill=%.1f/s)", capacity, refillRatePerSecond);
    }
}
