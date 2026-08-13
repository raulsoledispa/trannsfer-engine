#!/usr/bin/env bash
#
# Builds both services, publishes their images to the target cluster and applies the Kubernetes
# manifest. Replaces the manual package / build / load / apply / restart sequence.
#
#   bash scripts/deploy.sh                     # full deployment
#   bash scripts/deploy.sh --skip-tests        # skip the Maven test phase
#   bash scripts/deploy.sh --service ledger-service
#   bash scripts/deploy.sh --no-build          # re-apply the manifest only
#
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

NAMESPACE="transfer-engine"
MANIFEST="k8s/transfer-engine.yaml"
IMAGE_PREFIX="bank"
TAG="latest"
REGISTRY=""
SKIP_TESTS="false"
BUILD="true"
SERVICES=()

log()  { printf '\n\033[1;34m==>\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33mwarning:\033[0m %s\n' "$*" >&2; }
die()  { printf '\033[1;31merror:\033[0m %s\n' "$*" >&2; exit 1; }

usage() {
    sed -n '2,10p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
    exit 0
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --namespace) NAMESPACE="$2"; shift 2 ;;
        --manifest)  MANIFEST="$2"; shift 2 ;;
        --tag)       TAG="$2"; shift 2 ;;
        --registry)  REGISTRY="${2%/}"; shift 2 ;;
        --service)   SERVICES+=("$2"); shift 2 ;;
        --skip-tests) SKIP_TESTS="true"; shift ;;
        --no-build)  BUILD="false"; shift ;;
        -h|--help)   usage ;;
        *)           die "unknown option: $1 (try --help)" ;;
    esac
done

if [[ ${#SERVICES[@]} -eq 0 ]]; then
    SERVICES=(ledger-service orchestrator-service)
fi

for service in "${SERVICES[@]}"; do
    [[ -d "$service" ]] || die "no such module: $service"
done

[[ -f "$MANIFEST" ]] || die "manifest not found: $MANIFEST"

# ---------------------------------------------------------------- tool discovery

if command -v kubectl >/dev/null 2>&1; then
    KUBECTL=(kubectl)
elif command -v minikube >/dev/null 2>&1; then
    # minikube ships its own matching client, so a standalone kubectl is not required.
    KUBECTL=(minikube kubectl --)
else
    die "neither kubectl nor minikube is on PATH"
fi

if command -v docker >/dev/null 2>&1; then
    ENGINE="docker"
elif command -v podman >/dev/null 2>&1; then
    ENGINE="podman"
elif [[ "$BUILD" == "true" ]]; then
    die "neither docker nor podman is on PATH (use --no-build to only apply the manifest)"
fi

MVNW="./mvnw"
[[ -x "$MVNW" ]] || MVNW="bash ./mvnw"

CONTEXT="$("${KUBECTL[@]}" config current-context 2>/dev/null || true)"
[[ -n "$CONTEXT" ]] || die "no active kubectl context"

# minikube keeps its own image store, so locally built images have to be loaded into it.
IS_MINIKUBE="false"
if [[ "$CONTEXT" == "minikube" ]] && command -v minikube >/dev/null 2>&1; then
    IS_MINIKUBE="true"
fi

log "context=$CONTEXT namespace=$NAMESPACE engine=${ENGINE:-none} services=${SERVICES[*]}"

# ---------------------------------------------------------------- build & publish

# Podman resolves an unqualified name to localhost/, which is not what Kubernetes looks up.
image_ref() {
    local service="$1" name="$IMAGE_PREFIX/$1-jvm:$TAG"
    if [[ -n "$REGISTRY" ]]; then
        printf '%s/%s' "$REGISTRY" "$name"
    elif [[ "$ENGINE" == "podman" ]]; then
        printf 'docker.io/%s' "$name"
    else
        printf '%s' "$name"
    fi
}

publish_to_minikube() {
    local ref="$1"
    if [[ "$ENGINE" == "podman" ]]; then
        local archive
        archive="$(mktemp -t transfer-engine-image-XXXXXX.tar)"
        # minikube cannot read podman's store directly; hand it a docker-format archive.
        podman save --format docker-archive -o "$archive" "$ref"
        minikube image load "$archive"
        rm -f "$archive"
    else
        minikube image load "$ref"
    fi
}

if [[ "$BUILD" == "true" ]]; then
    for service in "${SERVICES[@]}"; do
        log "packaging $service"
        if [[ "$SKIP_TESTS" == "true" ]]; then
            $MVNW -q -pl "$service" -am package -DskipTests
        else
            $MVNW -q -pl "$service" -am package
        fi

        ref="$(image_ref "$service")"
        log "building image $ref"
        "$ENGINE" build -f "$service/src/main/docker/Dockerfile.jvm" -t "$ref" "$service"

        if [[ "$IS_MINIKUBE" == "true" ]]; then
            log "loading $ref into minikube"
            publish_to_minikube "$ref"
        elif [[ -n "$REGISTRY" ]]; then
            log "pushing $ref"
            "$ENGINE" push "$ref"
        else
            warn "$ref exists only on this host; pass --registry so the cluster can pull it"
        fi
    done
fi

# ---------------------------------------------------------------- apply & roll out

if grep -q 'change-me-before-deploying' "$MANIFEST"; then
    warn "$MANIFEST still contains the placeholder database passwords"
fi

log "applying $MANIFEST"
"${KUBECTL[@]}" apply -f "$MANIFEST"

for service in "${SERVICES[@]}"; do
    # The manifest pins :latest with imagePullPolicy IfNotPresent, so rebuilding an image does
    # not change the pod spec and nothing would restart on its own.
    log "restarting $service"
    "${KUBECTL[@]}" -n "$NAMESPACE" rollout restart "deployment/$service"
    "${KUBECTL[@]}" -n "$NAMESPACE" rollout status "deployment/$service" --timeout=300s
done

log "deployed"
"${KUBECTL[@]}" -n "$NAMESPACE" get pods
