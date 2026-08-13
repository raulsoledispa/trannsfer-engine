# transfer-engine

## Kubernetes deployment

The [Kubernetes manifest](k8s/transfer-engine.yaml) deploys both services with their own PostgreSQL StatefulSet, persistent volume, resource limits, and health probes.

Before applying it, replace the two `change-me-before-deploying` passwords and publish the JVM images to an image registry accessible by the cluster:

```shell
./mvnw -pl ledger-service -am package
docker build -f ledger-service/src/main/docker/Dockerfile.jvm -t bank/ledger-service-jvm:latest ledger-service

./mvnw -pl orchestrator-service -am package
docker build -f orchestrator-service/src/main/docker/Dockerfile.jvm -t bank/orchestrator-service-jvm:latest orchestrator-service
```

Update the image references in the manifest if your registry uses a different name, then apply it:

```shell
kubectl apply -f k8s/transfer-engine.yaml
```

Resources are deployed to the `transfer-engine` namespace. The ledger gRPC endpoint is internal-only and accepts calls from the orchestrator on port `9000`.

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

It produces the `quarkus-run.jar` file in the `target/quarkus-app/` directory.
Be aware that it’s not an _über-jar_ as the dependencies are copied into the `target/quarkus-app/lib/` directory.

The application is now runnable using `java -jar target/quarkus-app/quarkus-run.jar`.

If you want to build an _über-jar_, execute the following command:

```shell script
./mvnw package -Dquarkus.package.jar.type=uber-jar
```

The application, packaged as an _über-jar_, is now runnable using `java -jar target/*-runner.jar`.
