package inventory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages atomic inventory (slot) counting for offerings.
 */
public class InventoryManager {

    /**
     * Remaining slots
     */
    private final AtomicInteger remainingSlots;

    /**
     * Total slots for this offering
     */
    private final int totalSlots;

    /**
     * Processed application IDs for idempotency
     */
    private final ConcurrentHashMap<String, Boolean> processedApplications;

    /**
     * Total allotted counter for metrics
     */
    private final AtomicInteger totalAllotted;

    /**
     * Initializes inventory for an offering.
     *
     * @param totalSlots the total number of slots available
     */
    public InventoryManager(int totalSlots) {
        if (totalSlots <= 0) {
            throw new IllegalArgumentException("totalSlots must be positive");
        }
        this.totalSlots = totalSlots;
        this.remainingSlots = new AtomicInteger(totalSlots);
        this.processedApplications = new ConcurrentHashMap<>();
        this.totalAllotted = new AtomicInteger(0);
    }

    /**
     * Atomically attempts to reserve slots for an application.
     *
     * @param applicationId unique application identifier for idempotency
     * @param quantity      number of slots to reserve
     * @return reservation outcome: 1 = success, 0 = insufficient inventory, -1 =
     *         duplicate
     */
    public int tryReserve(String applicationId, int quantity) {
        // Step 1: Idempotency check
        if (processedApplications.putIfAbsent(applicationId, Boolean.TRUE) != null) {
            return -1; // Duplicate application
        }

        // Step 2: Atomic check-and-decrement
        while (true) {
            int current = remainingSlots.get();

            // Insufficient inventory
            if (current < quantity) {
                // Rollback idempotency marker since we didn't actually allot
                processedApplications.remove(applicationId);
                return 0;
            }

            // Attempt atomic decrement
            if (remainingSlots.compareAndSet(current, current - quantity)) {
                // Success
                totalAllotted.addAndGet(quantity);
                return 1;
            }
        }
    }

    /**
     * Reserves a specific quantity without idempotency check.
     * Used internally by Pro-Rata strategy during batch allotment.
     *
     * @param quantity number of slots to reserve
     * @return true if reservation successful
     */
    public boolean reserveWithoutIdempotency(int quantity) {
        while (true) {
            int current = remainingSlots.get();
            if (current < quantity)
                return false;
            if (remainingSlots.compareAndSet(current, current - quantity)) {
                totalAllotted.addAndGet(quantity);
                return true;
            }
        }
    }

    // ─────────────── Metrics / Observability ───────────────

    /**
     * Returns remaining available slots
     */
    public int getRemainingSlots() {
        return remainingSlots.get();
    }

    /**
     * Returns total slots allotted so far
     */
    public int getTotalAllotted() {
        return totalAllotted.get();
    }

    /**
     * Returns total configured slots
     */
    public int getTotalSlots() {
        return totalSlots;
    }

    /**
     * Checks if inventory is exhausted
     */
    public boolean isExhausted() {
        return remainingSlots.get() <= 0;
    }

    /**
     * Returns count of processed unique applications
     */
    public int getProcessedCount() {
        return processedApplications.size();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String toString() {
        return String.format("Inventory{total=%d, remaining=%d, allotted=%d, processed=%d}",
                totalSlots, remainingSlots.get(), totalAllotted.get(), processedApplications.size());
    }
}
