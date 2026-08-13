package org.bank.orchestrator.domain;

import java.util.Objects;

public final class Transfer {

    private final TransactionId transactionId;
    private final AccountId sourceAccountId;
    private final AccountId targetAccountId;
    private final Money amount;
    private final TransferStatus status;

    private Transfer(
            TransactionId transactionId,
            AccountId sourceAccountId,
            AccountId targetAccountId,
            Money amount,
            TransferStatus status) {
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId must not be null");
        this.sourceAccountId = Objects.requireNonNull(sourceAccountId, "sourceAccountId must not be null");
        this.targetAccountId = Objects.requireNonNull(targetAccountId, "targetAccountId must not be null");
        this.amount = Objects.requireNonNull(amount, "amount must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
    }

    public static Transfer open(
            TransactionId transactionId, AccountId sourceAccountId, AccountId targetAccountId, Money amount) {
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("amount must be greater than zero");
        }
        return new Transfer(transactionId, sourceAccountId, targetAccountId, amount, TransferStatus.PENDING);
    }

    public static Transfer reconstitute(
            TransactionId transactionId,
            AccountId sourceAccountId,
            AccountId targetAccountId,
            Money amount,
            TransferStatus status) {
        return new Transfer(transactionId, sourceAccountId, targetAccountId, amount, status);
    }

    public TransactionId transactionId() {
        return transactionId;
    }

    public AccountId sourceAccountId() {
        return sourceAccountId;
    }

    public AccountId targetAccountId() {
        return targetAccountId;
    }

    public Money amount() {
        return amount;
    }

    public TransferStatus status() {
        return status;
    }

    public boolean hasSameInstructionAs(AccountId sourceAccountId, AccountId targetAccountId, Money amount) {
        return this.sourceAccountId.equals(sourceAccountId)
                && this.targetAccountId.equals(targetAccountId)
                && this.amount.equals(amount);
    }

    public Transfer fundsReserved() {
        requireStatus(TransferStatus.PENDING, "reserve funds");
        return withStatus(TransferStatus.RESERVED);
    }

    public Transfer reservationRejected() {
        requireStatus(TransferStatus.PENDING, "reject a reservation");
        return withStatus(TransferStatus.REJECTED);
    }

    public Transfer ledgerUnavailable() {
        requireStatus(TransferStatus.PENDING, "record ledger unavailability");
        return withStatus(TransferStatus.LEDGER_UNAVAILABLE);
    }

    public Transfer confirmed() {
        requireStatus(TransferStatus.RESERVED, "confirm");
        return withStatus(TransferStatus.COMPLETED);
    }

    public Transfer compensated() {
        requireStatus(TransferStatus.RESERVED, "compensate");
        return withStatus(TransferStatus.CANCELLED_COMPENSATED);
    }

    public Transfer compensationFailed() {
        requireStatus(TransferStatus.RESERVED, "record a compensation failure");
        return withStatus(TransferStatus.COMPENSATION_FAILED);
    }

    private Transfer withStatus(TransferStatus nextStatus) {
        return new Transfer(transactionId, sourceAccountId, targetAccountId, amount, nextStatus);
    }

    private void requireStatus(TransferStatus expected, String action) {
        if (status != expected) {
            throw new IllegalStateException("cannot " + action + " while transfer is " + status);
        }
    }
}
