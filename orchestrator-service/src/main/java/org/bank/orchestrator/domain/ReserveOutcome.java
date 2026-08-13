package org.bank.orchestrator.domain;

public sealed interface ReserveOutcome {

    record Reserved(TransactionId transactionId, Money amount) implements ReserveOutcome {}

    record InsufficientFunds(Money available, Money requested) implements ReserveOutcome {}

    record AccountNotFound(AccountId accountId) implements ReserveOutcome {}
}
