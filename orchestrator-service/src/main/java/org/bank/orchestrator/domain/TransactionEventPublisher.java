package org.bank.orchestrator.domain;

public interface TransactionEventPublisher {

    void publish(Transfer transfer);
}
