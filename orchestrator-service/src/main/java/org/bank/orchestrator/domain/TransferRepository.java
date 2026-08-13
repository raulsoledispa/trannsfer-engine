package org.bank.orchestrator.domain;

import java.util.Optional;

public interface TransferRepository {

    TransferCreation createIfAbsent(Transfer transfer);

    void save(Transfer transfer);

    Optional<Transfer> findBy(TransactionId transactionId);
}
