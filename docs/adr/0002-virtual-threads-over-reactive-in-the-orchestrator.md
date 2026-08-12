# ADR-002: Virtual threads over reactive in the orchestrator

**Status:** Accepted
**Date:** 2026-08-12

## Context

The `orchestrator-service` runs the Saga: for every incoming transfer it makes two or three
sequential gRPC calls to the `ledger-service` and waits for each one. The work is almost
entirely I/O wait, not CPU.


## Decision

We will use **virtual threads** (`@RunOnVirtualThread`) for the REST endpoints and the Saga
orchestration in `orchestrator-service`.

The Saga is a state machine, and state machines are read and debugged as sequences. Virtual
threads let the code look like the flow(reserve, confirm, compensate on failure).

## Consequences

**Positive**

- Saga logic reads sequentially.
- Stack traces and debuggers work normally, which matters when tracing a failed transfer.
- MicroProfile Fault Tolerance annotations apply directly to blocking method calls.
- Scales like reactive for I/O-bound work, without the reactive programming model.

**Negative**

- `synchronized` blocks and legacy native calls pin the carrier thread and silently destroy
  the benefit.
