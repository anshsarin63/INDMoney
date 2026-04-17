package ratelimit;

/**
 * Strategy interface for rate limiting algorithms.
 */
public interface RateLimitStrategy {

    /**
     * Attempts to acquire permission for a request from the given client.
     *
     * @param clientId identifier of the requesting client (e.g., userId or IP)
     * @return {@code true} if the request is allowed, {@code false} if rate-limited
     */
    public boolean tryAcquire(String clientId);

    /**
     * Returns the name of this rate limiting algorithm (for logging/metrics).
     *
     * @return algorithm name
     */
    public String getName();
}
