package org.bank.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final AccountId ACCOUNT_ID = new AccountId("ACC-100");

    private static Money usd(String amount) {
        return new Money(new BigDecimal(amount), USD);
    }

    @Test
    void givenSufficientAvailableBalance_whenReservingFunds_thenTheAmountMovesFromAvailableToReservedLeavingTotalUnchanged() {
        Account account = Account.open(ACCOUNT_ID, usd("1000.00"));

        ReserveResult result = account.reserve(new TransactionId("txn-1"), usd("100.00"));

        Account after = reservedAccount(result);
        assertThat(after.available()).isEqualTo(usd("900.00"));
        assertThat(after.reserved()).isEqualTo(usd("100.00"));
        assertThat(after.total()).isEqualTo(usd("1000.00"));
    }

    @Test
    void givenAnInsufficientAvailableBalance_whenReservingFunds_thenInsufficientFundsIsReturnedAndStateIsUntouched() {
        Account account = Account.open(ACCOUNT_ID, usd("50.00"));

        ReserveResult result = account.reserve(new TransactionId("txn-1"), usd("100.00"));

        assertThat(result).isEqualTo(new ReserveResult.InsufficientFunds(usd("50.00"), usd("100.00")));
        assertThat(account.available()).isEqualTo(usd("50.00"));
        assertThat(account.reserved()).isEqualTo(usd("0.00"));
    }

    @Test
    void givenAZeroAmount_whenReservingFunds_thenAnIllegalArgumentExceptionIsThrown() {
        Account account = Account.open(ACCOUNT_ID, usd("1000.00"));

        assertThatThrownBy(() -> account.reserve(new TransactionId("txn-zero"), usd("0.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must be greater than zero");
    }

    @Test
    void givenAnExistingReservation_whenReservingTheSameTransactionIdWithTheSameAmount_thenTheResultIsIdempotent() {
        Account account = Account.open(ACCOUNT_ID, usd("1000.00"));
        TransactionId transactionId = new TransactionId("txn-1");
        Account afterFirst = reservedAccount(account.reserve(transactionId, usd("100.00")));

        ReserveResult secondAttempt = afterFirst.reserve(transactionId, usd("100.00"));

        Account afterSecond = reservedAccount(secondAttempt);
        assertThat(afterSecond.available()).isEqualTo(usd("900.00"));
        assertThat(afterSecond.reserved()).isEqualTo(usd("100.00"));
    }

    @Test
    void givenAReservedTransaction_whenConfirming_thenTheReservationIsRemovedAndTotalIsReducedByThatAmount() {
        Account account = Account.open(ACCOUNT_ID, usd("1000.00"));
        TransactionId transactionId = new TransactionId("txn-1");
        Account reserved = reservedAccount(account.reserve(transactionId, usd("100.00")));

        ConfirmResult result = reserved.confirm(transactionId);

        Account after = switch (result) {
            case ConfirmResult.Confirmed confirmed -> confirmed.account();
            case ConfirmResult.NotReserved notReserved ->
                    throw new AssertionError("expected Confirmed but got " + notReserved);
            case ConfirmResult.AccountNotFound accountNotFound ->
                    throw new AssertionError("expected Confirmed but got " + accountNotFound);
        };
        assertThat(after.available()).isEqualTo(usd("900.00"));
        assertThat(after.reserved()).isEqualTo(usd("0.00"));
        assertThat(after.total()).isEqualTo(usd("900.00"));
    }

    @Test
    void givenAnUnknownTransaction_whenConfirming_thenNotReservedIsReturned() {
        Account account = Account.open(ACCOUNT_ID, usd("1000.00"));
        TransactionId neverReserved = new TransactionId("txn-unknown");

        ConfirmResult result = account.confirm(neverReserved);

        assertThat(result).isEqualTo(new ConfirmResult.NotReserved(neverReserved));
    }

    @Test
    void givenAReservedTransaction_whenReleasing_thenTheAvailableBalanceIsRestoredToItsExactPriorValue() {
        Account account = Account.open(ACCOUNT_ID, usd("1000.00"));
        TransactionId transactionId = new TransactionId("txn-1");
        Account reserved = reservedAccount(account.reserve(transactionId, usd("100.00")));

        ReleaseResult result = reserved.release(transactionId);

        Account after = switch (result) {
            case ReleaseResult.Released released -> released.account();
            case ReleaseResult.NothingToRelease nothingToRelease ->
                    throw new AssertionError("expected Released but got " + nothingToRelease);
        };
        assertThat(after.available()).isEqualTo(usd("1000.00"));
        assertThat(after.reserved()).isEqualTo(usd("0.00"));
    }

    @Test
    void givenAConfirmedTransaction_whenReleasing_thenNothingToReleaseIsReturned() {
        Account account = Account.open(ACCOUNT_ID, usd("1000.00"));
        TransactionId transactionId = new TransactionId("txn-1");
        Account reserved = reservedAccount(account.reserve(transactionId, usd("100.00")));
        Account confirmed = switch (reserved.confirm(transactionId)) {
            case ConfirmResult.Confirmed c -> c.account();
            case ConfirmResult.NotReserved n -> throw new AssertionError("expected Confirmed but got " + n);
            case ConfirmResult.AccountNotFound a -> throw new AssertionError("expected Confirmed but got " + a);
        };

        ReleaseResult result = confirmed.release(transactionId);

        assertThat(result).isEqualTo(new ReleaseResult.NothingToRelease(transactionId));
    }

    @Test
    void givenAnAccount_whenReserving_thenTheOriginalAccountIsNotMutated() {
        Account original = Account.open(ACCOUNT_ID, usd("1000.00"));

        original.reserve(new TransactionId("txn-1"), usd("100.00"));

        assertThat(original.available()).isEqualTo(usd("1000.00"));
        assertThat(original.reserved()).isEqualTo(usd("0.00"));
    }

    @Test
    void givenAnAccount_whenCrediting_thenAvailableAndTotalIncreaseByTheCreditedAmount() {
        Account account = Account.open(new AccountId("ACC-200"), usd("500.00"));

        Account after = account.credit(usd("100.00"));

        assertThat(after.available()).isEqualTo(usd("600.00"));
        assertThat(after.total()).isEqualTo(usd("600.00"));
    }

    @Test
    void givenAnExistingReservation_whenReservingTheSameTransactionIdWithADifferentAmount_thenAnIllegalArgumentExceptionIsThrown() {
        Account account = Account.open(ACCOUNT_ID, usd("1000.00"));
        TransactionId transactionId = new TransactionId("txn-1");
        Account reserved = reservedAccount(account.reserve(transactionId, usd("100.00")));

        assertThatThrownBy(() -> reserved.reserve(transactionId, usd("500.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void givenPersistedPendingReservations_whenReconstitutingAnAccount_thenReservedAndTotalReflectThem() {
        TransactionId transactionId = new TransactionId("txn-1");
        Reservation pending = new Reservation(transactionId, usd("100.00"));

        Account account = Account.reconstitute(ACCOUNT_ID, usd("900.00"), List.of(pending));

        assertThat(account.available()).isEqualTo(usd("900.00"));
        assertThat(account.reserved()).isEqualTo(usd("100.00"));
        assertThat(account.total()).isEqualTo(usd("1000.00"));
    }

    @Test
    void givenTwoPersistedReservationsForTheSameTransactionId_whenReconstitutingAnAccount_thenAnIllegalArgumentExceptionIsThrown() {
        TransactionId transactionId = new TransactionId("txn-1");
        Reservation first = new Reservation(transactionId, usd("100.00"));
        Reservation duplicate = new Reservation(transactionId, usd("200.00"));

        assertThatThrownBy(() -> Account.reconstitute(ACCOUNT_ID, usd("900.00"), List.of(first, duplicate)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Account reservedAccount(ReserveResult result) {
        return switch (result) {
            case ReserveResult.Reserved reserved -> reserved.account();
            case ReserveResult.InsufficientFunds insufficientFunds ->
                    throw new AssertionError("expected Reserved but got " + insufficientFunds);
            case ReserveResult.AccountNotFound accountNotFound ->
                    throw new AssertionError("expected Reserved but got " + accountNotFound);
        };
    }
}
