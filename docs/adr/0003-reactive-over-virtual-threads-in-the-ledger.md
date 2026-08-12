# ADR-003: Reactive over virtual threads in the ledger

**Status:** Accepted
**Date:** 2026-08-12

## Context

The `ledger-service` is the accounting core, closed to the outside. It is the fan-in point of
the system: every Saga step from every `orchestrator-service` replica lands here, so it sees
several times the request rate of the edge.

## Decision

We will use the **reactive model** for the gRPC service layer in `ledger-service`, 
over a non-blocking PostgreSQL driver.

The deciding factor is behaviour under pressure at the busiest point in the system: waiting
for a connection must not cost a thread. This keeps the ledger responsive and degrades
gracefully instead of collapsing when the database is the constraint.


## Consequences

**Positive**

- Requests waiting on a saturated connection pool cost continuations, not threads.
- Highest concurrency per pod at the system's fan-in point.


**Negative**

- Requires Hibernate Reactive rather than classic Panache.
  smaller and transaction and locking semantics are more awkward to express.
- Reactive stack traces are harder to read when tracing a failed transfer.
