package org.bank.ledger.application.port.out;

import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.TransactionId;

/**
 * States which reservation-lifecycle transition {@code save} must persist
 * alongside the two account balances. {@code Account} exposes only its
 * aggregate {@code reserved()} total, not individual reservations, so the
 * use case — which knows exactly which operation just ran — states the
 * transition explicitly rather than the adapter inferring it from balance
 * deltas.
 */
public record ReservationRecord(
        TransactionId transactionId,
        AccountId sourceAccountId,
        AccountId targetAccountId,
        Money amount,
        ReservationStatus status) {
}
