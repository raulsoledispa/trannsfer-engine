package org.bank.ledger.domain;

public sealed interface ConfirmResult {

    record Confirmed(Account account, TransactionId transactionId, Money confirmedAmount) implements ConfirmResult {}

    record NotReserved(TransactionId transactionId) implements ConfirmResult {}

    record AccountNotFound(AccountId accountId) implements ConfirmResult {}
}
