package service;

import model.AllotmentResult;
import model.Application;
import ratelimit.RateLimitStrategy;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Rate-limiting proxy for the allotment service.
 * 
 * <p>
 * Implements the <b>Proxy Pattern</b> as it wraps the real
 * {@link AllotmentService}
 * and intercepts every call to check the rate limiter before delegating.
 * </p>
 */
public class RateLimitingProxy implements AllotmentService {

    private final AllotmentService realService;
    private final RateLimitStrategy rateLimitStrategy;

    /**
     * Counter for rate-limited requests (for metrics)
     */
    private final AtomicLong rateLimitedCount;

    /**
     * Counter for total requests passing through the proxy
     */
    private final AtomicLong totalRequests;

    /**
     * Constructs a rate-limiting proxy.
     *
     * @param realService       the actual allotment service to delegate to
     * @param rateLimitStrategy the rate limiting algorithm to apply
     */
    public RateLimitingProxy(AllotmentService realService, RateLimitStrategy rateLimitStrategy) {
        this.realService = realService;
        this.rateLimitStrategy = rateLimitStrategy;
        this.rateLimitedCount = new AtomicLong(0);
        this.totalRequests = new AtomicLong(0);
    }

    /**
     * Intercepts the apply call, applies rate limiting, then delegates.
     */
    @Override
    public AllotmentResult apply(Application application) {
        totalRequests.incrementAndGet();

        // Step 1: Check rate limit using the configured strategy
        String clientId = application.getUserId();

        if (!rateLimitStrategy.tryAcquire(clientId)) {
            // Rate limited: reject immediately without touching inventory
            rateLimitedCount.incrementAndGet();
            return AllotmentResult.rateLimited(application.getApplicationId());
        }

        // Step 2: Rate limit passed: delegate to the real service
        return realService.apply(application);
    }

    // ─────────────── Metrics ───────────────

    /**
     * Returns count of rate-limited requests
     */
    public long getRateLimitedCount() {
        return rateLimitedCount.get();
    }

    /**
     * Returns total requests that passed through the proxy
     */
    public long getTotalRequests() {
        return totalRequests.get();
    }

    /**
     * Returns the rate limiter strategy name
     */
    public String getRateLimiterName() {
        return rateLimitStrategy.getName();
    }
}
