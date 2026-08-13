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

The ledger host defaults to `localhost` and is overridden with the `LEDGER_GRPC_HOST`
environment variable.

Adding `X-Dev-Fail-Confirm: unavailable` to a `POST` forces the ledger confirmation to fail and
exercises compensation. It only works when both services are **built** with the `dev` profile,
which in practice means running them through `quarkus:dev`; a `./mvnw package` artifact drops
`DevConfirmFailureRequestFilter`, the only class that reads the header, leaving the rest of the
path inert. See the [root README](../README.md#forcing-a-confirmation-failure).



## Test

### Unit tests

```shell
./mvnw -pl orchestrator-service -am test
```

### Integration tests

```shell
./mvnw -pl orchestrator-service -am verify -DskipITs=false
```


### API Testing

[`postman/transfer-engine-api-tests.postman_collection.json`](../postman/transfer-engine-api-tests.postman_collection.json)
exercises the REST API end to end, with assertions on status codes, response shape, trace
propagation and Saga state transitions. Import it into Postman with **Import → File**, or run it
headless with Newman.

#### Point it at a running orchestrator

The collection ships these variables; only `baseUrl` normally needs changing:

| Variable | Default | Meaning |
|---|---|---|
| `baseUrl` | `http://localhost:8081` | where the orchestrator listens |
| `sourceAccountId` | `ACC-100` | seeded account, 2000.00 USD |
| `targetAccountId` | `ACC-200` | seeded account, 500.00 USD |
| `currency` | `USD` | |
| `traceId` | `postman-transfer-engine-trace` | prefix for the `X-Trace-Id` of every request |
| `transactionId` | *(empty)* | captured at runtime by the creation requests |

The default port is `8081` because the ledger already occupies `8080` when both run locally, so
start the orchestrator on the other port:

#### Forcing a confirmation failure

Sending `X-Dev-Fail-Confirm: unavailable` on `POST /api/v1/transactions` makes the
`ConfirmTransaction` call to the ledger fail, so the full compensation path can be observed end
to end (the transfer ends as `CANCELLED_COMPENSATED`).

Both services must be started with `quarkus:dev`. What decides availability is the profile the
artifact was **built** with, not where it runs, so the feature is not available in the container
images or in the Kubernetes deployment, and setting `QUARKUS_PROFILE=dev` at runtime does not
enable it.

The ledger side is gated differently again: its interceptor also ships in every build, and is
disabled at runtime by `ledger.dev-confirm-failure.enabled`, which defaults to `false` and is
only `true` under the `dev` profile.

```shell
./mvnw -pl orchestrator-service -am quarkus:dev -Dquarkus.http.port=8081
```

Against the Kubernetes deployment, forward the service and keep `baseUrl` matching the local port:

```shell
kubectl -n transfer-engine port-forward svc/orchestrator-service 8081:8080
```

#### Trace propagation

Two collection-level scripts cover every request, so nothing has to be repeated per request:

- A pre-request script attaches a fresh `Idempotency-Key` to every `POST /api/v1/transactions`
  that does not already carry one, so requests can be re-run without colliding with the
  idempotency rule.
- The same script gives every `/api/` request its own `X-Trace-Id`, built as
  `{{traceId}}-<random>`. The prefix identifies the run as coming from this collection and the
  suffix makes a single request greppable in the orchestrator logs. A request that sets the
  header itself keeps its own value. Both parts are trimmed because
  `transfer_audit_event.trace_id` is `varchar(64)`.
- A test script then asserts the orchestrator echoed the exact value back. `/q/health` is
  excluded: it is not a JAX-RS resource, so `TraceIdFilter` never sees it and no `X-Trace-Id`
  comes back.

### What the folders cover

| Folder | Covers |
|---|---|
| `01` | health endpoint |
| `02` | a valid transfer reaching `COMPLETED`, then read back by id |
| `03` | business rejections — insufficient funds, unknown source, unknown target |
| `04` | request validation, eleven malformed payloads returning `400` |
| `05` | unknown transaction id returning `404` |
| `06` | forced confirmation failure and compensation to `CANCELLED_COMPENSATED` |
| `07` | idempotency — the same key and body does not create a second transfer |
| `08` | undefined edges: same-account transfer, and an SSE stream to inspect by hand |

Folder `06` only passes when **both** services run under the `dev` profile, since it depends on
the `X-Dev-Fail-Confirm` header described in the [root README](../README.md#forcing-a-confirmation-failure).
It fails against the container images and the Kubernetes deployment, where the header is inert by
design. Folder `08` is exploratory: its SSE request is meant to be watched, not asserted.

### Running it from the CLI

Folder `08` holds an SSE request that keeps its connection open by design, so a plain
`newman run` over the whole collection never terminates. Name the folders you want instead:

```shell
npx newman run postman/transfer-engine-api-tests.postman_collection.json \
  --env-var baseUrl=http://localhost:8081 \
  --folder 01_Dado_el_orquestador_disponible_Cuando_se_consulta_salud_Entonces_responde_200 \
  --folder 02_Dado_una_transferencia_valida_Cuando_se_crea_Entonces_queda_COMPLETED \
  --folder 03_Dados_resultados_de_negocio_Cuando_se_crea_una_transferencia_Entonces_responde_201_con_REJECTED \
  --folder 04_Dadas_entradas_invalidas_Cuando_se_crea_una_transferencia_Entonces_responde_400 \
  --folder 05_Dado_un_id_inexistente_Cuando_se_consulta_Entonces_responde_404 \
  --folder 07_Dada_la_misma_clave_de_idempotencia_Cuando_se_reintenta_Entonces_no_duplica_la_transferencia
```

Folder `06` is left out because it needs the `dev` profile, and `08` because it is exploratory.
Add `--timeout-request 15000` if you would rather run everything and let the streaming request
abort on its own; it will be reported as a failure.
## Architecture decisions

- [ADR-001: gRPC over REST for inter-service communication](../docs/adr/0001-grpc-over-rest-for-inter-service-communication.md)
- [ADR-002: Virtual threads over reactive in the orchestrator](../docs/adr/0002-virtual-threads-over-reactive-in-the-orchestrator.md)
- [ADR-006: Compensation failure and dead letter](../docs/adr/0006-compensation-failure-and-dead-letter.md)
