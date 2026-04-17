package ratelimit;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Leaky Bucket rate limiting strategy.
 * 
 * <p>
 * <b>Algorithm:</b> Requests enter a queue (bucket) of fixed capacity.
 * The bucket "leaks" (processes) requests at a constant rate. If the bucket
 * is full when a new request arrives, the request is rejected.
 * </p>
 */
public class LeakyBucketStrategy implements RateLimitStrategy {

    private final int capacity;
    private final double drainRatePerSecond;
    private final AtomicInteger currentWaterLevel;
    private volatile long lastDrainTimestampMs;

    /**
     * Constructs a LeakyBucketStrategy.
     *
     * @param capacity           max requests the bucket can hold
     * @param drainRatePerSecond rate at which "water" (requests) drains out
     */
    public LeakyBucketStrategy(int capacity, double drainRatePerSecond) {
        if (capacity <= 0)
            throw new IllegalArgumentException("capacity must be positive");
        if (drainRatePerSecond <= 0)
            throw new IllegalArgumentException("drainRate must be positive");
        this.capacity = capacity;
        this.drainRatePerSecond = drainRatePerSecond;
        this.currentWaterLevel = new AtomicInteger(0);
        this.lastDrainTimestampMs = System.currentTimeMillis();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean tryAcquire(String clientId) {
        // Drain water based on elapsed time
        drain();

        // Try to add one unit of water (one request)
        while (true) {
            int current = currentWaterLevel.get();
            if (current >= capacity) {
                return false; // Bucket is full — reject
            }
            if (currentWaterLevel.compareAndSet(current, current + 1)) {
                return true; // Successfully added to bucket
            }
            // CAS failed — another thread modified it, retry
        }
    }

    /**
     * Drains water from the bucket based on elapsed time.
     */
    private void drain() {
        long now = System.currentTimeMillis();
        long elapsedMs = now - lastDrainTimestampMs;

        if (elapsedMs > 0) {
            int waterToDrain = (int) (elapsedMs * (drainRatePerSecond / 1000.0));

            if (waterToDrain > 0) {
                int current = currentWaterLevel.get();
                int newLevel = Math.max(0, current - waterToDrain);
                currentWaterLevel.compareAndSet(current, newLevel);
                lastDrainTimestampMs = now;
            }
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getName() {
        return String.format("LeakyBucket(capacity=%d, drain=%.1f/s)", capacity, drainRatePerSecond);
    }
}
