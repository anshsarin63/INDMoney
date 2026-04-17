package model;

/**
 * Represents a financial offering (IPO or Bond) available for subscription.
 * 
 * <p>
 * <b>Example:</b>
 * </p>
 * 
 * <pre>
 * Offering ipo = new Offering("IPO-2026-001", "INDMoney IPO", OfferingType.IPO, 1000);
 * </pre>
 */
public class Offering {

    /**
     * Type of financial offering.
     */
    public enum OfferingType {
        // Initial Public Offering
        IPO,
        // Fixed-income bond offering
        BOND
    }

    private final String id;
    private final String name;
    private final OfferingType type;
    private final int totalSlots;

    /**
     * Constructs a new Offering.
     *
     * @param id         unique identifier for this offering
     * @param name       human-readable name
     * @param type       IPO or BOND
     * @param totalSlots total number of slots available for allotment
     */
    public Offering(String id, String name, OfferingType type, int totalSlots) {
        if (totalSlots <= 0) {
            throw new IllegalArgumentException("totalSlots must be positive, got: " + totalSlots);
        }
        this.id = id;
        this.name = name;
        this.type = type;
        this.totalSlots = totalSlots;
    }

    /**
     * Returns the offering ID
     */
    public String getId() {
        return id;
    }

    /**
     * Returns the offering name
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the offering type
     */
    public OfferingType getType() {
        return type;
    }

    /**
     * Returns the total number of slots available
     */
    public int getTotalSlots() {
        return totalSlots;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String toString() {
        return String.format("Offering{id='%s', name='%s', type=%s, totalSlots=%d}",
                id, name, type, totalSlots);
    }
}
