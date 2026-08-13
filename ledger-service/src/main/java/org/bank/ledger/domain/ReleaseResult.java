package org.bank.ledger.domain;

public sealed interface ReleaseResult {

    record Released(Account account, TransactionId transactionId, Money releasedAmount) implements ReleaseResult {}

    record NothingToRelease(TransactionId transactionId) implements ReleaseResult {}
}
