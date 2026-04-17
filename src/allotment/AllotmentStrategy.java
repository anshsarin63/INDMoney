package allotment;

import inventory.InventoryManager;
import model.AllotmentResult;
import model.Application;

/**
 * Strategy interface for allotment algorithms.
 * 
 * <p>
 * Implements the <b>Strategy Pattern</b> : different allotment algorithms
 * can be swapped at runtime without modifying the engine. This enables
 * the system to support different business requirements:
 * </p>
 * 
 * <ul>
 * <li><b>FCFS (First-Come-First-Served):</b> Fair by arrival order.</li>
 * <li><b>Pro-Rata:</b> Proportional allocation based on demand.</li>
 * </ul>
 */
public interface AllotmentStrategy {

    /**
     * Process an application for allotment.
     *
     * @param application the user's application
     * @param inventory   the inventory manager for atomic slot counting
     * @return the result of the allotment attempt
     */
    public AllotmentResult process(Application application, InventoryManager inventory);

    /**
     * Returns the name of this allotment strategy.
     *
     * @return human-readable strategy name
     */
    public String getName();
}
