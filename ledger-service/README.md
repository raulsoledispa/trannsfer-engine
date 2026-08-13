# Ledger Service

The accounting core of the Fund Transfer Engine. It is reachable internally over gRPC only and owns account balances, reservations, confirmations, and compensation.

- Uses a reactive request path with Hibernate Reactive and PostgreSQL.
- Listens for gRPC on port `9000`.
- Applies versioned Flyway migrations at startup.
- Preserves money invariants through atomic, idempotent Saga steps.

## Run locally

From the repository root:

```shell
./mvnw -pl ledger-service -am quarkus:dev
```

When no datasource URL is configured, Quarkus Dev Services provides PostgreSQL. Health endpoints remain available under `/q/health`.

## Test

### Unit tests

```shell
./mvnw -pl ledger-service -am test
```

### Integration tests

```shell
./mvnw -pl ledger-service -am verify -DskipITs=false
```

## Architecture decisions

- [ADR-001: gRPC over REST for inter-service communication](../docs/adr/0001-grpc-over-rest-for-inter-service-communication.md)
- [ADR-003: Reactive over virtual threads in the ledger](../docs/adr/0003-reactive-over-virtual-threads-in-the-ledger.md)
- [ADR-004: PostgreSQL for ledger persistence](../docs/adr/0004-postgresql-for-ledger-persistence.md)
