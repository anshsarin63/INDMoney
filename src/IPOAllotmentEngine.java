import allotment.FCFSAllotmentStrategy;
import allotment.ProRataAllotmentStrategy;
import inventory.InventoryManager;
import model.AllotmentResult;
import model.Application;
import ratelimit.LeakyBucketStrategy;
import ratelimit.RateLimitStrategy;
import ratelimit.TokenBucketStrategy;
import service.AllotmentService;
import service.AllotmentServiceImpl;
import service.RateLimitingProxy;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Flash IPO/Bond Allotment Engine .
 */
public class IPOAllotmentEngine {

    private static final int TOTAL_SLOTS = 1000;
    private static final int TOTAL_APPLICANTS = 100000;
    private static final String OFFERING_ID = "IPO-2026-INDMONEY";

    /**
     * Main method to run the IPO Allotment Engine.
     */
    public static void main(String[] args) throws Exception {

        // Scenario 1: FCFS: No Rate Limiting
        runFCFSTest(null, "FCFS: No Rate Limiting");

        // Scenario 2: FCFS + Token Bucket
        runFCFSTest(new TokenBucketStrategy(5, 2.0), "FCFS + Token Bucket");

        // Scenario 3: FCFS + Leaky Bucket
        runFCFSTest(new LeakyBucketStrategy(5000, 10000.0), "FCFS + Leaky Bucket");

        // Scenario 4: Pro-Rata Allotment
        runProRataTest();

        // Scenario 5: Idempotency
        runIdempotencyTest();
    }

    // ─── FCFS Load Test ─────────────────────────────────────────────────────

    /**
     * Runs the FCFS (First-Come, First-Served) allotment test with optional rate
     * limiting.
     * 
     * @param rateLimitStrategy The rate limiting strategy to use (null for no rate
     *                          limiting).
     * @param scenarioName      The name of the scenario to display.
     */
    private static void runFCFSTest(RateLimitStrategy rateLimitStrategy, String scenarioName)
            throws Exception {
        System.out.println("\n=== " + scenarioName + " ===");

        InventoryManager inventory = new InventoryManager(TOTAL_SLOTS);
        AllotmentService service = new AllotmentServiceImpl(new FCFSAllotmentStrategy(), inventory);

        if (rateLimitStrategy != null) {
            service = new RateLimitingProxy(service, rateLimitStrategy);
        }

        AtomicInteger allotted = new AtomicInteger(0);
        AtomicInteger noInventory = new AtomicInteger(0);
        AtomicInteger rateLimited = new AtomicInteger(0);

        final AllotmentService svc = service;
        long start = System.nanoTime();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < TOTAL_APPLICANTS; i++) {
                final int id = i;
                futures.add(executor.submit(() -> {
                    AllotmentResult r = svc.apply(
                            new Application("APP-" + id, "USER-" + id, OFFERING_ID, 1));
                    switch (r.getStatus()) {
                        case ALLOTTED -> allotted.incrementAndGet();
                        case REJECTED_NO_INVENTORY -> noInventory.incrementAndGet();
                        case REJECTED_RATE_LIMITED -> rateLimited.incrementAndGet();
                        default -> {
                        }
                    }
                }));
            }
            for (Future<?> f : futures)
                f.get();
        }

        long ms = (System.nanoTime() - start) / 1000000;

        System.out.printf("  Allotted:      %,d / %,d%n", allotted.get(), TOTAL_SLOTS);
        System.out.printf("  No Inventory:  %,d%n", noInventory.get());
        System.out.printf("  Rate Limited:  %,d%n", rateLimited.get());
        System.out.printf("  Time:          %,d ms  |  Throughput: %,d req/s%n",
                ms, ms > 0 ? (TOTAL_APPLICANTS * 1000L / ms) : 0);
        System.out.println("  PASS: " + (allotted.get() <= TOTAL_SLOTS));
    }

    // ─── Pro-Rata Load Test ─────────────────────────────────────────────────

    /**
     * Runs the Pro-Rata allotment test.
     */
    private static void runProRataTest() throws Exception {
        System.out.println("\n=== Pro-Rata Allotment ===");

        InventoryManager inventory = new InventoryManager(TOTAL_SLOTS);
        ProRataAllotmentStrategy strategy = new ProRataAllotmentStrategy();
        AllotmentService service = new AllotmentServiceImpl(strategy, inventory);

        int numApplicants = 500;
        Random rng = new Random(42);

        // Phase 1: Collect
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < numApplicants; i++) {
                final int id = i;
                final int qty = rng.nextInt(10) + 1;
                futures.add(executor
                        .submit(() -> service.apply(new Application("PRA-" + id, "USER-" + id, OFFERING_ID, qty))));
            }
            for (Future<?> f : futures)
                f.get();
        }

        // Phase 2: Allot
        List<AllotmentResult> results = strategy.executeAllotment(inventory);
        int totalAllotted = results.stream()
                .filter(AllotmentResult::isSuccess)
                .mapToInt(AllotmentResult::getAllottedQuantity)
                .sum();

        System.out.printf("  Applicants:    %d%n", numApplicants);
        System.out.printf("  Allotted:      %,d / %,d slots%n", totalAllotted, TOTAL_SLOTS);
        System.out.printf("  Remaining:     %d%n", inventory.getRemainingSlots());
        System.out.println("  PASS: " + (totalAllotted <= TOTAL_SLOTS));
    }

    // ─── Idempotency Test ───────────────────────────────────────────────────

    /**
     * Runs the Idempotency test.
     */
    private static void runIdempotencyTest() throws Exception {
        System.out.println("\n=== Idempotency (Duplicate Detection) ===");

        InventoryManager inventory = new InventoryManager(TOTAL_SLOTS);
        AllotmentService service = new AllotmentServiceImpl(new FCFSAllotmentStrategy(), inventory);

        AtomicInteger allotted = new AtomicInteger(0);
        AtomicInteger duplicates = new AtomicInteger(0);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 1000; i++) {
                futures.add(executor.submit(() -> {
                    AllotmentResult r = service.apply(
                            new Application("RETRY-001", "USER-001", OFFERING_ID, 1));
                    if (r.getStatus() == AllotmentResult.Status.ALLOTTED)
                        allotted.incrementAndGet();
                    if (r.getStatus() == AllotmentResult.Status.REJECTED_DUPLICATE)
                        duplicates.incrementAndGet();
                }));
            }
            for (Future<?> f : futures)
                f.get();
        }

        System.out.printf("  Retries:       1,000%n");
        System.out.printf("  Allotted:      %d%n", allotted.get());
        System.out.printf("  Duplicates:    %d%n", duplicates.get());
        System.out.println("  PASS: " + (allotted.get() == 1 && duplicates.get() == 999));
    }
}
