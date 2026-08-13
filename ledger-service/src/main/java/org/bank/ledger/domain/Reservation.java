package org.bank.ledger.domain;

public record Reservation(TransactionId transactionId, Money amount) {

    public Reservation {
        if (transactionId == null) {
            throw new IllegalArgumentException("transactionId must not be null");
        }
        if (amount == null) {
            throw new IllegalArgumentException("amount must not be null");
        }
    }
}
