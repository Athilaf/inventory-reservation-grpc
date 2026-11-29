# Inventory Reservation Service (Java, Spring Boot, gRPC)

[![Tests](https://github.com/Athilaf/inventory-reservation-grpc/actions/workflows/ci.yml/badge.svg)](https://github.com/Athilaf/inventory-reservation-grpc/actions/workflows/ci.yml)

A small gRPC microservice that reserves and releases inventory stock without
overselling under concurrent requests — the classic e-commerce correctness
bug, solved with optimistic concurrency control instead of a database lock.

## The problem this solves

Two requests both read "10 units available" for the same SKU and both try
to reserve 6. Naive read-then-write lets both succeed — 12 units sold out of
10. A pessimistic lock (mutex, `SELECT ... FOR UPDATE`) fixes it but costs
throughput under contention. This project uses optimistic concurrency
instead: read a versioned record, attempt an atomic compare-and-swap, and
retry on conflict instead of blocking.

## Architecture

```mermaid
flowchart LR
    Client[gRPC client] -->|ReserveStock / ReleaseStock / GetStock| Adapter["InventoryGrpcService\n(gRPC adapter — no business logic)"]
    Adapter --> Domain["InventoryService\n(pure domain logic, no gRPC/Spring import)"]
    Domain --> Store["ConcurrentHashMap<SKU, StockRecord>\n(in-memory, atomic compare-and-swap)"]
```

The domain layer has zero dependency on gRPC or Spring — it's tested on its
own with plain JUnit, and the gRPC layer is tested separately over an
in-process server, exactly mirroring grpc-java's own recommended testing
pattern (no real network port in either test suite).

## The compare-and-swap retry loop

```mermaid
flowchart TD
    Start["reserve(sku, quantity)"] --> Read["Read current StockRecord\n(availableQuantity, version)"]
    Read --> Enough{"available >= quantity?"}
    Enough -- No --> Insufficient["Return INSUFFICIENT_STOCK\n(no mutation)"]
    Enough -- Yes --> CAS["ConcurrentHashMap.replace(sku, current, updated)\n(atomic compare-and-swap)"]
    CAS -- won --> Success["Return SUCCESS"]
    CAS -- lost race --> Retry{"Retries left?"}
    Retry -- Yes --> Read
    Retry -- No --> Conflict["Return CONCURRENCY_CONFLICT"]
```

A losing thread never overwrites another thread's successful update — it
just re-reads the fresh record and tries again. `InventoryServiceTest`
includes a 50-thread test racing to reserve 1 unit each from a stock of 20:
exactly 20 succeed, 30 report insufficient stock, and the final count is
never wrong.

## What's in this repository

- **`domain/`** — `InventoryService` (the compare-and-swap logic above) and
  its result types. No framework imports; this is what the unit tests and
  the concurrency test exercise directly.
- **`grpc/`** — `InventoryGrpcService`, a thin adapter mapping domain
  results to gRPC responses and status codes (e.g. unknown SKU →
  `NOT_FOUND`).
- **`config/`** — wires the gRPC server into the Spring Boot application
  lifecycle (`SmartLifecycle`) without pulling in a third-party Spring/gRPC
  starter — fewer version-compatibility variables, same result.
- **`src/main/proto/inventory.proto`** — the service contract, compiled by
  `protobuf-maven-plugin` during the build.

## Running the tests yourself

```bash
mvn test
```

## What's validated by CI

`.github/workflows/ci.yml` runs `mvn test` on a clean Ubuntu runner —
compiles the `.proto` contract, runs the domain unit tests (including the
concurrency test) and the in-process gRPC tests. No external service or
database required.

## License

MIT — see `LICENSE`.
