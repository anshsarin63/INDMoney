# IPO Subscription & Allotment Engine 

---

## 1. Business Problem

As wealth management platforms scale their ecosystems, providing users with exclusive access to high-yield Corporate Bonds, SGBs, and highly anticipated IPOs is a core value proposition. To drive user engagement, these offerings are increasingly structured as "Flash Sales" or limited-time subscription windows. 

When a platform sends a push notification to millions of active users announcing a 10% yield Corporate Bond with limited inventory, the system experiences an immediate, explosive traffic spike. The "thundering herd" problem manifests as hundreds of thousands of users concurrently tapping the "Apply" button within the exact same second.

**The Business Mandate:**
The platform acts as the trusted broker for these instruments. If the broker has secured an allotment of exactly **1,000 units** for its users, the system must allot **exactly 1,000 units**, never 1,001. 

Overselling inventory creates a catastrophic scenario for a financial platform:
1. Financial Liability
2. Regulatory Risk
3. Loss of User Trust

Therefore, the Allotment Engine must be flawlessly accurate (zero overselling) and highly resilient (zero downtime) under extreme concurrency.

### Core Engineering Challenges

To execute this flawlessly, the engineering team must solve:

| Challenge | Description |
|-----------|-------------|
| **Correctness under High Concurrency** | In a multi-threaded JVM, a standard "read-check-write" database flow leads to race conditions. Two concurrent users must never both "see" the last remaining bond and both succeed in reserving it. The engine must guarantee atomic operations. |
| **Zero Overselling Guarantee** | The fundamental business invariant must hold strictly, regardless of how many requests hit the backend at the exact same microsecond. |
| **Traffic Survival & Backpressure** | The core allotment logic may be fast, but 100K simultaneous requests will flood application server thread pools, exhaust database connection pools, and crash downstream dependencies (like the Payment Gateway). The system needs dynamic rate limiting (backpressure) to shed excess load. |
| **Fairness & Regulatory Compliance** | Different financial offerings require distinctly different allotment algorithms. An exclusive corporate bond might be First-Come-First-Served (FCFS), while a regulated IPO requires a Pro-Rata (proportional) distribution model. The engine architecture must be pluggable. |
| **Distributed Idempotency** | During high load, users often spam the "Apply" button, or the mobile app automatically retries on timeout. The system must recognize duplicate submissions of the exact same subscription application and prevent it from consuming multiple inventory slots. |

---

## 2. Architecture

The system is structured as a layered pipeline. Each layer has a single responsibility, and layers communicate through well-defined interfaces.

```
┌──────────────────────────────────────────────────────────────────┐
│                         REQUEST FLOW                             │
│                                                                  │
│   User Request                                                   │
│       │                                                          │
│       ▼                                                          │
│   ┌────────────────────────┐                                     │
│   │   RATE LIMITING LAYER  │  "Should we process this request?"  │
│   │   (Backpressure)       │                                     │
│   └───────────┬────────────┘                                     │
│               │ allowed                                          │
│               ▼                                                  │
│   ┌────────────────────────┐                                     │
│   │   ALLOTMENT LAYER      │  "How do we allot?"                 │
│   │   (Business Logic)     │                                     │
│   └───────────┬────────────┘                                     │
│               │                                                  │
│               ▼                                                  │
│   ┌────────────────────────┐                                     │
│   │   INVENTORY LAYER      │  "Are slots available?"             │
│   │   (Atomic Counting)    │  Atomic check-and-decrement         │
│   └────────────────────────┘                                     │
│                                                                  │
└──────────────────────────────────────────────────────────────────┘
```

### Layer Responsibilities

**Rate Limiting Layer** — Acts as a gatekeeper. Protects the downstream allotment and inventory layers from being overwhelmed. Rejects excess traffic early with a fast "too many requests" response, before it touches any shared state.

**Allotment Layer** — Contains the business logic for how slots should be distributed. This layer is pluggable. Different algorithms can be swapped without affecting the rest of the system.

**Inventory Layer** — The single source of truth for remaining slot count. Provides an atomic "check-and-decrement" operation that is immune to race conditions, even under millions of concurrent accesses.

---

## 3. Design Patterns

### 3.1 Proxy Pattern — Rate Limiting as a Transparent Wrapper

```
          ┌──────────────────────┐
          │   Service Interface  │  ← Both implement this
          └──────────┬───────────┘
                     │
       ┌─────────────┴──────────────┐
       │                            │
┌──────┴──────────┐    ┌────────────┴────────────┐
│  Rate Limiting  │    │  Real Allotment Service  │
│  Proxy          │───►│                          │
│                 │    │  (delegates to strategy) │
└─────────────────┘    └──────────────────────────┘
```

**How it works:** The rate-limiting proxy and the real allotment service both implement the same interface. The caller interacts with that interface. It has no knowledge of whether it's talking to the proxy or the real service. The proxy intercepts each request, checks the rate limiter, and either rejects immediately or delegates to the real service.

**Why this pattern:**
- **Transparency** — Callers don't know rate limiting exists
- **Single Responsibility** — Rate limiting logic is completely isolated from allotment logic
- **Composability** — Additional proxies (logging, circuit breaking, authentication) can be stacked without modifying any existing code

**Backpressure effect:** By rejecting excess requests at the proxy layer, we ensure that the inventory layer (the most contended resource) only receives a sustainable volume of requests.

---

### 3.2 Strategy Pattern — Pluggable Algorithms

The Strategy Pattern is applied in two places:

#### Rate Limiting Strategies

```
         ┌────────────────────────┐
         │  Rate Limit Strategy   │  ← Interface
         │  + tryAcquire(client)  │
         └────────────┬───────────┘
                      │
        ┌─────────────┴──────────────┐
        │                            │
┌───────┴──────────┐    ┌────────────┴───────────┐
│  Token Bucket    │    │  Leaky Bucket          │
│                  │    │                        │
│  Allows bursts   │    │  Constant drain rate   │
│  Per-client      │    │  Global, no bursts     │
└──────────────────┘    └────────────────────────┘
```

**Token Bucket** — Each client gets a bucket of tokens that refills at a steady rate. A request consumes one token. If the bucket is empty, the request is rejected. This allows short bursts (up to bucket capacity) while enforcing an average rate over time. Ideal for per-user rate limiting.

**Leaky Bucket** — Incoming requests fill a shared queue. The queue drains at a constant rate. If the queue is full, new requests are rejected. This produces a smooth, constant output rate with no bursts. Ideal for protecting downstream services that need a steady request flow.

#### Allotment Strategies

```
         ┌────────────────────────┐
         │  Allotment Strategy    │  ← Interface
         │  + process(app, inv)   │
         └────────────┬───────────┘
                      │
        ┌─────────────┴──────────────┐
        │                            │
┌───────┴──────────┐    ┌────────────┴───────────┐
│  First-Come      │    │  Pro-Rata              │
│  First-Served    │    │  (Proportional)        │
│                  │    │                        │
│  Immediate       │    │  Phase 1: Collect      │
│  reservation     │    │  Phase 2: Distribute   │
└──────────────────┘    └────────────────────────┘
```

**FCFS (First-Come-First-Served)** — Each application immediately attempts an atomic reservation. If slots are available, the applicant gets their full requested quantity. If not, they're rejected. Simple, deterministic, and lowest latency.

**Pro-Rata (Proportional)** — Operates in two phases:
1. **Collection Phase** — All applications are queued during a subscription window. Each applicant receives an acknowledgment that their application is pending.
2. **Allotment Phase** — After the window closes, slots are distributed proportionally:
   ```
   allotted(i) = floor( (requested(i) / total_demand) × total_supply )
   ```
   Remainder slots (from floor rounding) are distributed to the largest unmet requests.

**Why this pattern:** Different financial products require different fairness models. Bond offerings may use FCFS. Oversubscribed IPOs may use proportional allotment. The strategy pattern lets the system switch algorithms at runtime without modifying any other component.

---

### 3.3 Atomic Inventory — The Correctness Guarantee

The inventory layer is where the most critical concurrency challenge lives. The fundamental operation is:

```
1. Read current remaining slots
2. Check if sufficient
3. Decrement by requested quantity
```

If steps 1-3 are not atomic, two threads can both read "1 slot remaining," both pass the check, and both decrement, resulting in overselling.

#### Idempotency

Each application carries a unique identifier. Before attempting a reservation, the system checks if this identifier has been seen before. If yes, the request is rejected as a duplicate. This prevents double-allotment when clients retry due to network timeouts.

In-memory, this is a concurrent set. In production, this would be a Redis SET with a TTL.

---

## 4. Complete Request Workflow

### FCFS Flow

```
User sends application
       │
       ▼
Rate Limiting Proxy receives request
       │
       ├── tryAcquire(userId) → REJECTED?
       │          │
       │          └── Return "Rate Limited" immediately
       │
       ▼ (allowed)
Allotment Service delegates to FCFS Strategy
       │
       ▼
Inventory Manager: tryReserve(applicationId, quantity)
       │
       ├── Idempotency check: seen this applicationId before?
       │          │
       │          └── YES → Return "Duplicate"
       │
       ├── Read remaining, check, decrement
       │          │
       │          ├── Insufficient → Return "No Inventory"
       │          │
       │          └── Success → Return "Allotted"
       │
       ▼
Result returned to user
```

### Pro-Rata Flow

```
Phase 1 — Collection Window (market open)
─────────────────────────────────────────────
   User₁ applies(qty=500) → "Queued"
   User₂ applies(qty=300) → "Queued"
   User₃ applies(qty=1200) → "Queued"
   ...
   All entries stored in a thread-safe queue

Phase 2 — Allotment (after market closes)
─────────────────────────────────────────────
   Total demand = 500 + 300 + 1200 = 2,000
   Total supply = 1,000

   User₁: floor(500/2000 × 1000)  = 250 slots
   User₂: floor(300/2000 × 1000)  = 150 slots
   User₃: floor(1200/2000 × 1000) = 600 slots
   ─────────────────────────────────────────
   Subtotal: 1,000 slots ✓

```

---

## 5. Production Scaling Roadmap

| Component | Current (In-Memory) | Production |
|-----------|-------------------|------------|
| Atomic counter | CAS loop on AtomicInteger | Redis Lua script (`EVALSHA`) |
| Idempotency store | Concurrent HashMap | Redis SET with TTL |
| Rate limiter state | Per-JVM instance | Redis-backed (distributed rate limiting) |
| Metrics | Console output | Prometheus + Grafana dashboards |
| Load testing | Virtual Threads harness | JMeter / Gatling |
| Horizontal scaling | Single JVM | Multiple instances behind load balancer, all sharing Redis |

---

## 6. Invariants Guaranteed

These properties hold under **any** level of concurrency:

1. **No Overselling** — `totalAllotted ≤ totalSlots` — always, unconditionally
2. **Request Accounting** — Every request produces exactly one outcome: allotted, rejected (no inventory), rejected (rate limited), or rejected (duplicate)
3. **Idempotency** — The same application identifier succeeds at most once, regardless of how many times it is submitted
4. **Inventory Consistency** — The inventory counter always reflects the true number of allotted slots

---

## 7. How to Build & Run

Ensure you have **Java 21+** installed (required for Virtual Threads).

### Manual Compilation

```bash
# 1. Compile all source files into the 'out' directory
javac -d out src\model\*.java src\ratelimit\*.java src\inventory\*.java src\allotment\*.java src\service\*.java src\IPOAllotmentEngine.java

# 2. Run the main engine
java -cp out IPOAllotmentEngine
```

---

## 8. Expected Output

Running the load test simulating 100,000 concurrent threads attempting to reserve 1,000 slots produces the following results:

```text
=== FCFS — No Rate Limiting ===
  Allotted:      1,000 / 1,000
  No Inventory:  99,000
  Rate Limited:  0
  Time:          184 ms  |  Throughput: 543,478 req/s
  PASS: true

=== FCFS + Token Bucket ===
  Allotted:      1,000 / 1,000
  No Inventory:  99,000
  Rate Limited:  0
  Time:          175 ms  |  Throughput: 571,428 req/s
  PASS: true

=== FCFS + Leaky Bucket ===
  Allotted:      1,000 / 1,000
  No Inventory:  4,860
  Rate Limited:  94,140
  Time:          76 ms  |  Throughput: 1,315,789 req/s
  PASS: true

=== Pro-Rata Allotment ===
  Applicants:    500
  Allotted:      1,000 / 1,000 slots
  Remaining:     0
  PASS: true

=== Idempotency (Duplicate Detection) ===
  Retries:       1,000
  Allotted:      1
  Duplicates:    999
  PASS: true
```
