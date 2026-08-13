package org.bank.orchestrator.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class TransferTest {

    private static final Currency USD = Currency.getInstance("USD");

    @Test
    void givenANewTransfer_whenCreatingIt_thenItStartsPending() {
        Transfer transfer = Transfer.open(
                new TransactionId("txn-1"),
                new AccountId("ACC-100"),
                new AccountId("ACC-200"),
                new Money(new BigDecimal("100.00"), USD));

        assertThat(transfer.status()).isEqualTo(TransferStatus.PENDING);
    }

    @Test
    void givenAPendingTransfer_whenFundsAreReserved_thenItMovesToReserved() {
        Transfer transfer = pendingTransfer();

        Transfer reserved = transfer.fundsReserved();

        assertThat(reserved.status()).isEqualTo(TransferStatus.RESERVED);
    }

    @Test
    void givenAPendingTransfer_whenTheReservationIsRejected_thenItMovesToRejected() {
        Transfer rejected = pendingTransfer().reservationRejected();

        assertThat(rejected.status()).isEqualTo(TransferStatus.REJECTED);
    }

    @Test
    void givenAPendingTransfer_whenTheLedgerIsUnavailable_thenItMovesToLedgerUnavailable() {
        Transfer unavailable = pendingTransfer().ledgerUnavailable();

        assertThat(unavailable.status()).isEqualTo(TransferStatus.LEDGER_UNAVAILABLE);
    }

    @Test
    void givenAReservedTransfer_whenConfirmed_thenItMovesToCompleted() {
        Transfer completed = reservedTransfer().confirmed();

        assertThat(completed.status()).isEqualTo(TransferStatus.COMPLETED);
    }

    @Test
    void givenAReservedTransfer_whenCompensated_thenItMovesToCancelledCompensated() {
        Transfer compensated = reservedTransfer().compensated();

        assertThat(compensated.status()).isEqualTo(TransferStatus.CANCELLED_COMPENSATED);
    }

    @Test
    void givenAReservedTransfer_whenCompensationFails_thenItMovesToCompensationFailed() {
        Transfer compensationFailed = reservedTransfer().compensationFailed();

        assertThat(compensationFailed.status()).isEqualTo(TransferStatus.COMPENSATION_FAILED);
    }

    @Test
    void givenAPendingTransfer_whenConfirming_thenAnIllegalStateExceptionIsThrown() {
        assertThatIllegalStateException().isThrownBy(pendingTransfer()::confirmed);
    }

    @Test
    void givenAPendingTransfer_whenCompensating_thenAnIllegalStateExceptionIsThrown() {
        assertThatIllegalStateException().isThrownBy(pendingTransfer()::compensated);
    }

    @Test
    void givenAReservedTransfer_whenReservingAgain_thenAnIllegalStateExceptionIsThrown() {
        assertThatIllegalStateException().isThrownBy(reservedTransfer()::fundsReserved);
    }

    @Test
    void givenACompletedTransfer_whenAnyTransitionIsAttempted_thenAnIllegalStateExceptionIsThrown() {
        assertNoTransitionIsAllowed(reservedTransfer().confirmed());
    }

    @Test
    void givenARejectedTransfer_whenAnyTransitionIsAttempted_thenAnIllegalStateExceptionIsThrown() {
        assertNoTransitionIsAllowed(pendingTransfer().reservationRejected());
    }

    @Test
    void givenACancelledCompensatedTransfer_whenAnyTransitionIsAttempted_thenAnIllegalStateExceptionIsThrown() {
        assertNoTransitionIsAllowed(reservedTransfer().compensated());
    }

    @Test
    void givenACompensationFailedTransfer_whenAnyTransitionIsAttempted_thenAnIllegalStateExceptionIsThrown() {
        assertNoTransitionIsAllowed(reservedTransfer().compensationFailed());
    }

    @Test
    void givenALedgerUnavailableTransfer_whenAnyTransitionIsAttempted_thenAnIllegalStateExceptionIsThrown() {
        assertNoTransitionIsAllowed(pendingTransfer().ledgerUnavailable());
    }

    @Test
    void givenATransfer_whenTransitioning_thenTheOriginalInstanceIsNotMutated() {
        Transfer pending = pendingTransfer();

        pending.fundsReserved();

        assertThat(pending.status()).isEqualTo(TransferStatus.PENDING);
    }

    @Test
    void givenANegativeAmount_whenCreatingMoney_thenAnIllegalArgumentExceptionIsThrown() {
        assertThatThrownBy(() -> new Money(new BigDecimal("-0.01"), USD))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void givenAZeroAmount_whenOpeningATransfer_thenAnIllegalArgumentExceptionIsThrown() {
        assertThatThrownBy(() -> Transfer.open(
                        new TransactionId("txn-zero"),
                        new AccountId("ACC-100"),
                        new AccountId("ACC-200"),
                        new Money(BigDecimal.ZERO, USD)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must be greater than zero");
    }

    @Test
    void givenAnAmountWithMoreThanTwoDecimalPlaces_whenCreatingMoney_thenAnIllegalArgumentExceptionIsThrown() {
        assertThatThrownBy(() -> new Money(new BigDecimal("100.001"), USD))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void givenATransfer_whenReadingItsFacts_thenItExposesItsImmutableBusinessData() {
        TransactionId transactionId = new TransactionId("txn-1");
        AccountId sourceAccountId = new AccountId("ACC-100");
        AccountId targetAccountId = new AccountId("ACC-200");
        Money amount = new Money(new BigDecimal("100.00"), USD);
        Transfer transfer = Transfer.open(transactionId, sourceAccountId, targetAccountId, amount);

        assertThat(transfer.transactionId()).isEqualTo(transactionId);
        assertThat(transfer.sourceAccountId()).isEqualTo(sourceAccountId);
        assertThat(transfer.targetAccountId()).isEqualTo(targetAccountId);
        assertThat(transfer.amount()).isEqualTo(amount);
    }

    @Test
    void givenPersistedTransferFacts_whenReconstituting_thenTheOriginalTerminalStatusIsRetained() {
        Transfer transfer = Transfer.reconstitute(
                new TransactionId("txn-1"),
                new AccountId("ACC-100"),
                new AccountId("ACC-200"),
                new Money(new BigDecimal("100.00"), USD),
                TransferStatus.CANCELLED_COMPENSATED);

        assertThat(transfer.status()).isEqualTo(TransferStatus.CANCELLED_COMPENSATED);
    }

    private static Transfer reservedTransfer() {
        return pendingTransfer().fundsReserved();
    }

    private static void assertNoTransitionIsAllowed(Transfer transfer) {
        assertThatIllegalStateException().isThrownBy(transfer::fundsReserved);
        assertThatIllegalStateException().isThrownBy(transfer::reservationRejected);
        assertThatIllegalStateException().isThrownBy(transfer::confirmed);
        assertThatIllegalStateException().isThrownBy(transfer::compensated);
        assertThatIllegalStateException().isThrownBy(transfer::compensationFailed);
        assertThatIllegalStateException().isThrownBy(transfer::ledgerUnavailable);
    }

    private static Transfer pendingTransfer() {
        return Transfer.open(
                new TransactionId("txn-1"),
                new AccountId("ACC-100"),
                new AccountId("ACC-200"),
                new Money(new BigDecimal("100.00"), USD));
    }
}
