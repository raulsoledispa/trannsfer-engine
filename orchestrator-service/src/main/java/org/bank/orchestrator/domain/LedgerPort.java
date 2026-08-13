package org.bank.orchestrator.domain;

public interface LedgerPort {

    ReserveOutcome reserveFunds(
            TransactionId transactionId, AccountId sourceAccountId, AccountId targetAccountId, Money amount);

    ConfirmOutcome confirmTransaction(TransactionId transactionId);

    CompensateOutcome compensateTransaction(TransactionId transactionId);
}
