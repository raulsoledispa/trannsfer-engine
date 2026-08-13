package org.bank.orchestrator.domain;

public sealed interface ConfirmOutcome {

    record Confirmed(TransactionId transactionId) implements ConfirmOutcome {}

    record NotReserved(TransactionId transactionId) implements ConfirmOutcome {}

    record AccountNotFound(AccountId accountId) implements ConfirmOutcome {}
}
