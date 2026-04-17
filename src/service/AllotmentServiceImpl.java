package service;

import allotment.AllotmentStrategy;
import inventory.InventoryManager;
import model.AllotmentResult;
import model.Application;

/**
 * Implementation of the allotment service.
 * 
 * <p>
 * This is the <b>Real Subject</b> in the Proxy Pattern. It contains the
 * actual business logic for processing allotment applications.
 * </p>
 */
public class AllotmentServiceImpl implements AllotmentService {

    private final AllotmentStrategy strategy;
    private final InventoryManager inventory;

    /**
     * Constructs the real allotment service.
     *
     * @param strategy  the allotment algorithm to use
     * @param inventory the inventory manager for slot counting
     */
    public AllotmentServiceImpl(AllotmentStrategy strategy, InventoryManager inventory) {
        this.strategy = strategy;
        this.inventory = inventory;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public AllotmentResult apply(Application application) {
        // Delegate to the strategy (FCFS or ProRata)
        return strategy.process(application, inventory);
    }

    /**
     * Returns the active strategy name
     */
    public String getStrategyName() {
        return strategy.getName();
    }

    /**
     * Returns the inventory manager for metrics
     */
    public InventoryManager getInventory() {
        return inventory;
    }
}
