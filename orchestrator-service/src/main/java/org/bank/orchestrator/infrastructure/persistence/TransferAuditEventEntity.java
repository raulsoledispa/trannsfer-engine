package org.bank.orchestrator.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transfer_audit_event")
public class TransferAuditEventEntity extends PanacheEntityBase {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    public UUID eventId;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    public String transactionId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    public Instant occurredAt;

    @Column(name = "previous_status", length = 32, updatable = false)
    public String previousStatus;

    @Column(name = "new_status", nullable = false, length = 32, updatable = false)
    public String newStatus;

    @Column(name = "step", nullable = false, length = 16, updatable = false)
    public String step;

    @Column(name = "outcome", nullable = false, length = 32, updatable = false)
    public String outcome;

    @Column(name = "failure_code", length = 32, updatable = false)
    public String failureCode;

    @Column(name = "trace_id", nullable = false, length = 64, updatable = false)
    public String traceId;

    public TransferAuditEventEntity() {
    }

    public TransferAuditEventEntity(
            UUID eventId,
            String transactionId,
            Instant occurredAt,
            String previousStatus,
            String newStatus,
            String step,
            String outcome,
            String failureCode,
            String traceId) {
        this.eventId = eventId;
        this.transactionId = transactionId;
        this.occurredAt = occurredAt;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.step = step;
        this.outcome = outcome;
        this.failureCode = failureCode;
        this.traceId = traceId;
    }
}
