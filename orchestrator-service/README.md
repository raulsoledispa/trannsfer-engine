# Orchestrator Service

The public edge service for the Fund Transfer Engine. It exposes a REST API and coordinates each transfer Saga with `ledger-service` through gRPC.

- Uses virtual threads for sequential Saga execution.
- Persists transfer workflow state in PostgreSQL.
- Retries transient ledger transport failures and compensates an unsuccessful confirmation.
- Sends unresolved compensation failures to the dead-letter path.

## Run locally

Start `ledger-service` first, then run from the repository root:

```shell
./mvnw -pl orchestrator-service -am quarkus:dev
```

The REST API is available at `/api/v1/transactions`:

- `POST /api/v1/transactions` creates a transfer.
- `GET /api/v1/transactions/{transactionId}` retrieves a transfer.
- `GET /api/v1/transactions/stream` streams transfer events using SSE.

## Test

### Unit tests

```shell
./mvnw -pl orchestrator-service -am test
```

### Integration tests

```shell
./mvnw -pl orchestrator-service -am verify -DskipITs=false
```

## Architecture decisions

- [ADR-001: gRPC over REST for inter-service communication](../docs/adr/0001-grpc-over-rest-for-inter-service-communication.md)
- [ADR-002: Virtual threads over reactive in the orchestrator](../docs/adr/0002-virtual-threads-over-reactive-in-the-orchestrator.md)
- [ADR-006: Compensation failure and dead letter](../docs/adr/0006-compensation-failure-and-dead-letter.md)
