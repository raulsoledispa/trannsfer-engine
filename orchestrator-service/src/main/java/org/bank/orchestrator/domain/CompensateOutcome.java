package org.bank.orchestrator.domain;

public sealed interface CompensateOutcome {

    record Compensated(TransactionId transactionId) implements CompensateOutcome {}

    record NothingToCompensate(TransactionId transactionId) implements CompensateOutcome {}
}
