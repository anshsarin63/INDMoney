package model;

/**
 * Represents a user's application to subscribe to a financial offering.
 * 
 * <p>
 * Each application captures the intent of a user to apply for a certain
 * quantity of slots in an offering. The application is timestamped at
 * creation for ordering in FCFS allotment.
 * </p>
 * 
 * <p>
 * The {@code applicationId} is a globally unique identifier used for
 * idempotency and ensuring the same application is not processed twice
 * even under retry scenarios.
 * </p>
 */
public class Application {

    private final String applicationId;
    private final String userId;
    private final String offeringId;
    private final int quantity;
    private final long timestampNanos;

    /**
     * Constructs a new Application.
     *
     * @param applicationId globally unique application identifier (for idempotency)
     * @param userId        the applying user's identifier
     * @param offeringId    the target offering's identifier
     * @param quantity      number of slots requested (must be positive)
     */
    public Application(String applicationId, String userId, String offeringId, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive, got: " + quantity);
        }
        this.applicationId = applicationId;
        this.userId = userId;
        this.offeringId = offeringId;
        this.quantity = quantity;
        this.timestampNanos = System.nanoTime();
    }

    /**
     * Returns the application ID
     */
    public String getApplicationId() {
        return applicationId;
    }

    /**
     * Returns the user ID
     */
    public String getUserId() {
        return userId;
    }

    /**
     * Returns the offering ID
     */
    public String getOfferingId() {
        return offeringId;
    }

    /**
     * Returns the quantity
     */
    public int getQuantity() {
        return quantity;
    }

    /**
     * Returns the timestamp in nanoseconds
     */
    public long getTimestampNanos() {
        return timestampNanos;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String toString() {
        return String.format("Application{appId='%s', userId='%s', offeringId='%s', qty=%d}",
                applicationId, userId, offeringId, quantity);
    }
}
