package org.bank.orchestrator.infrastructure.persistence;

import java.util.UUID;
import org.bank.orchestrator.domain.TransferAuditEvent;

final class TransferAuditEventMapper {

    private TransferAuditEventMapper() {
    }

    static TransferAuditEventEntity toEntity(TransferAuditEvent event) {
        return new TransferAuditEventEntity(
                UUID.randomUUID(),
                event.transactionId().value(),
                event.occurredAt(),
                event.previousStatus().map(Enum::name).orElse(null),
                event.newStatus().name(),
                event.step().name(),
                event.outcome().name(),
                event.failureCode().map(Enum::name).orElse(null),
                event.traceId().value());
    }
}
