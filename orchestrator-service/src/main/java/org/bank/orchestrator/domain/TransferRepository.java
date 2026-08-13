package org.bank.orchestrator.domain;

import java.util.Optional;

public interface TransferRepository {

    TransferCreation createIfAbsent(Transfer transfer, TransferAuditEvent auditEvent);

    void save(Transfer transfer, TransferAuditEvent auditEvent);

    Optional<Transfer> findBy(TransactionId transactionId);
}
