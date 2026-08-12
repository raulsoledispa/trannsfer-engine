# ADR-005: Retry only on transient transport failures

**Status:** Accepted
**Date:** 2026-08-12

## Context

Calls from `orchestrator-service` to `ledger-service` fail for two unrelated reasons, and they
must not be treated the same way.

A **transport failure** means the answer is unknown: the ledger was unreachable, or the
deadline expired before a reply arrived. Retrying may succeed.

A **business rejection** means the ledger answered, and the answer was no — insufficient
funds, unknown account. Retrying cannot change the outcome; it only burns the latency budget
and delays the response to the client.

A retry is also dangerous when the answer is unknown: the first attempt may have committed
before the connection dropped, so a naive retry can reserve the same funds twice.

## Decision

We will retry **only** transient gRPC transport failures — `UNAVAILABLE` and
`DEADLINE_EXCEEDED` — with a bounded attempt count and jittered backoff.

Business outcomes never reach the retry path, because they are not exceptions. The ledger
returns them as a typed result in the response message, and the adapter maps them to a domain
result. `@Retry` is therefore configured against a whitelist of transport exception types, and
correctness does not depend on anyone remembering to exclude a business case.


## Consequences

**Positive**

- Insufficient funds returns immediately instead of after several pointless attempts.
- The retry rule is expressed as exception types, so it is verifiable in a unit test.
- Duplicate delivery is safe, since idempotency is enforced at the store.

**Negative**

- The ledger must classify every outcome deliberately: a business rejection thrown as a gRPC
  exception would silently become retryable.
- Requires a richer response message than a bare status code, and mapping code in the adapter.
