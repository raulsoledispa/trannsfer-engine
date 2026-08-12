# ADR-001: gRPC over REST for inter-service communication

**Status:** Accepted
**Date:** 2026-08-12

## Context
We are building a microservices-based system where backend service need to communicate with others.
The system is composed of two microservices: `orchestrator-service`, the only
component exposed to external clients, and `ledger-service`, the accounting core.

## Decision

We will use gRPC  for internal microservice-to-microservice communication, while 
continuing to use REST for public APIs.

## Consequences

**Positive**

- Lower Latency
- Strongly typed contracts
- Better support for streaming and real-time workflows.

**Negative**

- Harder for humans to inspect requests/responses directly vs JSON.
- Additional learning curve.

