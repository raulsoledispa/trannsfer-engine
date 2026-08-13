package org.bank.orchestrator.application;

import jakarta.enterprise.context.ApplicationScoped;
import java.time.Instant;
import java.util.Optional;
import org.bank.orchestrator.domain.AuditFailureCode;
import org.bank.orchestrator.domain.AuditOutcome;
import org.bank.orchestrator.domain.SagaStep;
import org.bank.orchestrator.domain.TraceId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferAuditEvent;

@ApplicationScoped
public class TransferAuditEventFactory {

    public TransferAuditEvent opened(Transfer transfer, TraceId traceId) {
        return event(transfer, Optional.empty(), SagaStep.INITIATION, AuditOutcome.SUCCEEDED, Optional.empty(), traceId);
    }

    public TransferAuditEvent transition(
            Transfer previous, Transfer next, SagaStep step, AuditOutcome outcome, TraceId traceId) {
        return event(next, Optional.of(previous.status()), step, outcome, Optional.empty(), traceId);
    }

    public TransferAuditEvent transportFailure(
            Transfer previous, Transfer next, SagaStep step, TraceId traceId) {
        return event(
                next,
                Optional.of(previous.status()),
                step,
                AuditOutcome.TRANSPORT_FAILURE,
                Optional.of(AuditFailureCode.LEDGER_UNAVAILABLE),
                traceId);
    }

    private static TransferAuditEvent event(
            Transfer transfer,
            Optional<org.bank.orchestrator.domain.TransferStatus> previousStatus,
            SagaStep step,
            AuditOutcome outcome,
            Optional<AuditFailureCode> failureCode,
            TraceId traceId) {
        return new TransferAuditEvent(
                transfer.transactionId(), previousStatus, transfer.status(), step, outcome, failureCode, traceId, Instant.now());
    }
}
