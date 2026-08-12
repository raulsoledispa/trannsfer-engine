# ADR-004: PostgreSQL for ledger persistence

**Status:** Accepted
**Date:** 2026-08-12

## Context

The system requires zero loss of funds and manages three balance states per account
(Available, Reserved, Total). The Saga has no distributed transaction to fall back on, so
each step — reserve, confirm, compensate — must be individually atomic and durable. A step
applied twice, or applied partially, invents or destroys money.


## Decision

We will use **PostgreSQL** as the ledger's store.

## Consequences

**Positive**

- Balances are durable, and invariants are enforceable by the schema, not only by code.
- Duplicate steps are rejected by a unique constraint rather than by application logic.
- Enables an append-only entry table as an audit trail, as a real ledger would keep.

**Negative**

- Hibernate Reactive is less widely used than classic Panache