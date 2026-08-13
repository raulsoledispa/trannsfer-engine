package org.bank.ledger.domain;

public sealed interface ReserveResult {

    record Reserved(Account account, TransactionId transactionId, Money reservedAmount) implements ReserveResult {}

    record InsufficientFunds(Money available, Money requested) implements ReserveResult {}

    record AccountNotFound(AccountId accountId) implements ReserveResult {}
}
