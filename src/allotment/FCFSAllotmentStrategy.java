package allotment;

import inventory.InventoryManager;
import model.AllotmentResult;
import model.Application;

/**
 * First-Come-First-Served (FCFS) allotment strategy.
 * 
 * <p>
 * <b>Algorithm:</b> Applications are processed in arrival order. Each
 * application attempts to reserve its full requested quantity atomically.
 * If sufficient inventory exists, the allotment succeeds immediately.
 * Otherwise, the application is rejected.
 * </p>
 */
public class FCFSAllotmentStrategy implements AllotmentStrategy {

    /**
     * {@inheritDoc}
     */
    @Override
    public AllotmentResult process(Application application, InventoryManager inventory) {
        // Delegate to the atomic inventory manager
        int result = inventory.tryReserve(application.getApplicationId(), application.getQuantity());

        switch (result) {
            case 1:
                // Success: slots reserved atomically
                return AllotmentResult.allotted(application.getApplicationId(), application.getQuantity());
            case 0:
                // Insufficient inventory
                return AllotmentResult.noInventory(application.getApplicationId());
            case -1:
                // Duplicate application (idempotency)
                return AllotmentResult.duplicate(application.getApplicationId());
            default:
                throw new IllegalStateException("Unexpected inventory result: " + result);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getName() {
        return "FCFS (First-Come-First-Served)";
    }
}
