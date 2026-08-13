# transfer-engine

Parent project for the modules
- orchestrator-service
- ledger-service

## Kubernetes deployment

The [Kubernetes manifest](k8s/transfer-engine.yaml) deploys both services with their own PostgreSQL StatefulSet, persistent volume, resource limits, and health probes.


### Deploying with the script

```shell
bash scripts/deploy.sh
```

[`scripts/deploy.sh`](scripts/deploy.sh) runs the whole sequence: it packages both modules, builds
the JVM images, publishes them to the active cluster, applies the manifest and restarts both
deployments, then waits for the rollouts and prints the resulting pods.

| Flag | Effect |
|---|---|
| `--skip-tests` | package without running the Maven test phase |
| `--service <module>` | build and roll out a single module; repeatable |
| `--no-build` | re-apply the manifest without rebuilding anything |
| `--registry <host>` | tag and push the images instead of loading them locally |
| `--tag <tag>` | image tag, default `latest` |
| `--namespace <ns>` | target namespace, default `transfer-engine` |


### Deploying by hand

```shell
./mvnw -pl ledger-service -am package
docker build -f ledger-service/src/main/docker/Dockerfile.jvm -t bank/ledger-service-jvm:latest ledger-service

./mvnw -pl orchestrator-service -am package
docker build -f orchestrator-service/src/main/docker/Dockerfile.jvm -t bank/orchestrator-service-jvm:latest orchestrator-service

kubectl apply -f k8s/transfer-engine.yaml
kubectl -n transfer-engine rollout restart deployment/ledger-service deployment/orchestrator-service
```

Update the image references in the manifest if your registry uses a different name.

Resources are deployed to the `transfer-engine` namespace. The ledger gRPC endpoint is internal-only and accepts calls from the orchestrator on port `9000`.

The orchestrator finds the ledger through the `LEDGER_GRPC_HOST` environment variable. It is a plain variable on purpose: the underlying property is `quarkus.grpc.clients.ledger-service.host`, and because the client name contains a dash, neither `QUARKUS_GRPC_CLIENTS__LEDGER_SERVICE__HOST` nor a `LEDGER_SERVICE_*` name is a safe way to set it — the first is silently ignored, and the second collides with the variables Kubernetes injects for the `ledger-service` Service.

This project uses Quarkus, the Supersonic Subatomic Java Framework.

If you want to learn more about Quarkus, please visit its website: <https://quarkus.io/>.

## Running the application in dev mode

You can run your application in dev mode that enables live coding using:

```shell script
./mvnw quarkus:dev
```

> **_NOTE:_**  Quarkus now ships with a Dev UI, which is available in dev mode only at <http://localhost:8080/q/dev/>.


## Packaging and running the application

The application can be packaged using:

```shell script
./mvnw package
```
