package allotment;

import inventory.InventoryManager;
import model.AllotmentResult;
import model.Application;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pro-Rata (Proportional) allotment strategy.
 * 
 * <p>
 * <b>Algorithm:</b> Operates in two phases:
 * </p>
 * <ol>
 * <li><b>Collection Phase:</b> All applications are collected into a
 * thread-safe queue during the subscription window. Each applicant receives a
 * {@code QUEUED_FOR_PRORATA} status immediately.</li>
 * <li><b>Allotment Phase:</b> After the window closes, slots are distributed
 * proportionally:
 * 
 * <pre>
 *       allottedQty(i) = floor( (requestedQty(i) / totalDemand) × totalSupply )
 * </pre>
 * 
 * Remaining slots (due to floor rounding) are distributed one-by-one to the
 * largest applicants.</li>
 * </ol>
 * 
 * <p>
 * <b>Example:</b>
 * </p>
 * 
 * <pre>
 * Supply: 1,000 slots
 * Applicant A: requested 500  → gets floor(500/2000 × 1000) = 250
 * Applicant B: requested 300  → gets floor(300/2000 × 1000) = 150
 * Applicant C: requested 1200 → gets floor(1200/2000 × 1000) = 600
 * Total demand: 2,000
 * Total allotted: 1,000
 * </pre>
 */
public class ProRataAllotmentStrategy implements AllotmentStrategy {

    /**
     * Thread-safe queue for collecting applications during the window
     */
    private final ConcurrentLinkedQueue<Application> applicationQueue;

    /**
     * Flag to indicate if the collection window is still open
     */
    private final AtomicBoolean windowOpen;

    /**
     * Store results for later retrieval
     */
    private final ConcurrentLinkedQueue<AllotmentResult> allotmentResults;

    /**
     * Constructor for ProRataAllotmentStrategy
     */
    public ProRataAllotmentStrategy() {
        this.applicationQueue = new ConcurrentLinkedQueue<>();
        this.windowOpen = new AtomicBoolean(true);
        this.allotmentResults = new ConcurrentLinkedQueue<>();
    }

    /**
     * During collection phase: queues the application.
     * During allotment phase: rejects (window closed).
     */
    @Override
    public AllotmentResult process(Application application, InventoryManager inventory) {
        if (!windowOpen.get()) {
            return AllotmentResult.noInventory(application.getApplicationId());
        }

        applicationQueue.offer(application);
        return AllotmentResult.queuedForProRata(application.getApplicationId());
    }

    /**
     * Closes the collection window and executes proportional allotment.
     * 
     * <p>
     * This method should be called once after the subscription window closes.
     * </p>
     *
     * @param inventory the inventory manager with available slots
     * @return list of allotment results for all queued applications
     */
    public List<AllotmentResult> executeAllotment(InventoryManager inventory) {
        // Close the window — no more applications accepted
        windowOpen.set(false);

        // Drain the queue into a list for processing
        List<Application> applications = new ArrayList<>();
        Application app;
        while ((app = applicationQueue.poll()) != null) {
            applications.add(app);
        }

        if (applications.isEmpty()) {
            return List.of();
        }

        int totalSupply = inventory.getRemainingSlots();
        List<AllotmentResult> results = new ArrayList<>();

        // Calculate total demand
        long totalDemand = applications.stream()
                .mapToLong(Application::getQuantity)
                .sum();

        if (totalDemand <= totalSupply) {
            // Demand <= Supply: everyone gets what they asked for
            for (Application a : applications) {
                if (inventory.reserveWithoutIdempotency(a.getQuantity())) {
                    results.add(AllotmentResult.allotted(a.getApplicationId(), a.getQuantity()));
                }
            }
        } else {
            // Oversubscribed: proportional allotment
            int allottedSoFar = 0;

            // Phase 1: Floor allocation
            List<int[]> allocations = new ArrayList<>(); // [index, allotted, requested]
            for (int i = 0; i < applications.size(); i++) {
                Application a = applications.get(i);
                int proportionalQty = (int) Math.floor(
                        ((double) a.getQuantity() / totalDemand) * totalSupply);
                // Ensure at least 0 and at most requested
                proportionalQty = Math.max(0, Math.min(proportionalQty, a.getQuantity()));
                allocations.add(new int[] { i, proportionalQty, a.getQuantity() });
                allottedSoFar += proportionalQty;
            }

            // Phase 2: Distribute remaining slots (due to floor rounding)
            int remaining = totalSupply - allottedSoFar;
            // Sort by largest unmet demand (requestedQty - allottedQty) descending
            allocations.sort((a1, a2) -> (a2[2] - a2[1]) - (a1[2] - a1[1]));

            for (int[] alloc : allocations) {
                if (remaining <= 0)
                    break;
                int canAdd = Math.min(remaining, alloc[2] - alloc[1]); // don't exceed requested
                alloc[1] += canAdd;
                remaining -= canAdd;
            }

            // Build results and reserve from inventory
            // Re-sort by original index to maintain order
            allocations.sort((a1, a2) -> a1[0] - a2[0]);

            for (int[] alloc : allocations) {
                Application a = applications.get(alloc[0]);
                int qty = alloc[1];
                if (qty > 0 && inventory.reserveWithoutIdempotency(qty)) {
                    results.add(AllotmentResult.allotted(a.getApplicationId(), qty));
                } else if (qty == 0) {
                    results.add(AllotmentResult.noInventory(a.getApplicationId()));
                }
            }
        }

        allotmentResults.addAll(results);
        return results;
    }

    /**
     * Returns the current queue size (applications waiting for allotment)
     */
    public int getQueueSize() {
        return applicationQueue.size();
    }

    /**
     * Returns whether the collection window is open
     */
    public boolean isWindowOpen() {
        return windowOpen.get();
    }

    /**
     * Returns all allotment results after execution
     */
    public List<AllotmentResult> getAllotmentResults() {
        return new ArrayList<>(allotmentResults);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getName() {
        return "Pro-Rata (Proportional Allotment)";
    }
}
