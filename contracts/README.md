# Contracts

Shared Protocol Buffers contracts for the Fund Transfer Engine. This module contains no application logic and is not deployable.

`ledger.proto` defines the internal `LedgerService` gRPC API used by `orchestrator-service` and `ledger-service`. Business outcomes are represented in response `oneof` fields; gRPC failures are reserved for technical transport errors.

## Build

From the repository root:

```shell
./mvnw -pl contracts install
```

The service modules consume this JAR and generate their gRPC stubs during their builds.

## Architecture decisions

- [ADR-001: gRPC over REST for inter-service communication](../docs/adr/0001-grpc-over-rest-for-inter-service-communication.md)
