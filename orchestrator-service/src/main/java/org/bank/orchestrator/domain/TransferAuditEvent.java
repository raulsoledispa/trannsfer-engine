package org.bank.orchestrator.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record TransferAuditEvent(
        TransactionId transactionId,
        Optional<TransferStatus> previousStatus,
        TransferStatus newStatus,
        SagaStep step,
        AuditOutcome outcome,
        Optional<AuditFailureCode> failureCode,
        TraceId traceId,
        Instant occurredAt) {

    public TransferAuditEvent {
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(previousStatus, "previousStatus must not be null");
        Objects.requireNonNull(newStatus, "newStatus must not be null");
        Objects.requireNonNull(step, "step must not be null");
        Objects.requireNonNull(outcome, "outcome must not be null");
        Objects.requireNonNull(failureCode, "failureCode must not be null");
        Objects.requireNonNull(traceId, "traceId must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    }
}
