package model;

/**
 * Result of an allotment attempt, encapsulating the outcome status,
 * the quantity allotted (if any), and the original application reference.
 */
public class AllotmentResult {

    /**
     * Possible outcomes of an allotment attempt.
     */
    public enum Status {
        // Application was successful and slots were allotted
        ALLOTTED,
        // Rejected because no inventory (slots) remaining
        REJECTED_NO_INVENTORY,
        // Rejected by rate limiter (too many requests)
        REJECTED_RATE_LIMITED,
        // Rejected because this application was already processed (idempotency)
        REJECTED_DUPLICATE,
        // Application is queued for pro-rata processing (pending allotment phase)
        QUEUED_FOR_PRORATA
    }

    private final Status status;
    private final int allottedQuantity;
    private final String applicationId;

    /**
     * Constructs an AllotmentResult.
     *
     * @param status           outcome of the allotment attempt
     * @param allottedQuantity number of slots actually allotted (0 if rejected)
     * @param applicationId    the application this result pertains to
     */
    public AllotmentResult(Status status, int allottedQuantity, String applicationId) {
        this.status = status;
        this.allottedQuantity = allottedQuantity;
        this.applicationId = applicationId;
    }

    /**
     * Factory: successful allotment
     */
    public static AllotmentResult allotted(String applicationId, int quantity) {
        return new AllotmentResult(Status.ALLOTTED, quantity, applicationId);
    }

    /**
     * Factory: rejected because of no inventory
     */
    public static AllotmentResult noInventory(String applicationId) {
        return new AllotmentResult(Status.REJECTED_NO_INVENTORY, 0, applicationId);
    }

    /**
     * Factory: rejected because of rate limited
     */
    public static AllotmentResult rateLimited(String applicationId) {
        return new AllotmentResult(Status.REJECTED_RATE_LIMITED, 0, applicationId);
    }

    /**
     * Factory: rejected because of duplicate
     */
    public static AllotmentResult duplicate(String applicationId) {
        return new AllotmentResult(Status.REJECTED_DUPLICATE, 0, applicationId);
    }

    /**
     * Factory: queued for pro-rata
     */
    public static AllotmentResult queuedForProRata(String applicationId) {
        return new AllotmentResult(Status.QUEUED_FOR_PRORATA, 0, applicationId);
    }

    /**
     * Returns the status of the allotment attempt
     */
    public Status getStatus() {
        return status;
    }

    /**
     * Returns the quantity allotted (if any)
     */
    public int getAllottedQuantity() {
        return allottedQuantity;
    }

    /**
     * Returns the application ID
     */
    public String getApplicationId() {
        return applicationId;
    }

    /**
     * Checks if the allotment was successful
     */
    public boolean isSuccess() {
        return status == Status.ALLOTTED;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String toString() {
        return String.format("AllotmentResult{status=%s, allotted=%d, appId='%s'}",
                status, allottedQuantity, applicationId);
    }
}
