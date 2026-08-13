package org.bank.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

/**
 * Pins the invariant CLAUDE.md requires a test for: total is conserved across
 * every Saga path, including compensation. Nothing is invented or destroyed
 * by a transfer, whichever way it ends.
 */
class MoneyConservationTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final AccountId SOURCE_ID = new AccountId("ACC-100");
    private static final AccountId TARGET_ID = new AccountId("ACC-200");

    private static Money usd(String amount) {
        return new Money(new BigDecimal(amount), USD);
    }

    @Test
    void givenATransferBetweenTwoAccounts_whenReservingThenConfirming_thenTheCombinedTotalIsConserved() {
        Account source = Account.open(SOURCE_ID, usd("1000.00"));
        Account target = Account.open(TARGET_ID, usd("500.00"));
        Money totalBefore = source.total().add(target.total());
        TransactionId transactionId = new TransactionId("txn-1");

        Account sourceReserved = reservedAccount(source.reserve(transactionId, usd("100.00")));
        ConfirmResult.Confirmed confirmed = confirmedResult(sourceReserved.confirm(transactionId));
        Account targetCredited = target.credit(confirmed.confirmedAmount());

        Money totalAfter = confirmed.account().total().add(targetCredited.total());
        assertThat(totalAfter).isEqualTo(totalBefore);
        assertThat(confirmed.account().available()).isEqualTo(usd("900.00"));
        assertThat(targetCredited.available()).isEqualTo(usd("600.00"));
    }

    @Test
    void givenAReservedTransfer_whenCompensating_thenBothBalancesAreRestoredToTheirExactPriorValues() {
        Account source = Account.open(SOURCE_ID, usd("1000.00"));
        Account target = Account.open(TARGET_ID, usd("500.00"));
        Money sourceAvailableBefore = source.available();
        Money targetAvailableBefore = target.available();
        TransactionId transactionId = new TransactionId("txn-1");

        Account sourceReserved = reservedAccount(source.reserve(transactionId, usd("100.00")));
        ReleaseResult.Released released = releasedResult(sourceReserved.release(transactionId));

        assertThat(released.account().available()).isEqualTo(sourceAvailableBefore);
        assertThat(released.account().reserved()).isEqualTo(usd("0.00"));
        assertThat(target.available()).isEqualTo(targetAvailableBefore);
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

    private static ConfirmResult.Confirmed confirmedResult(ConfirmResult result) {
        return switch (result) {
            case ConfirmResult.Confirmed confirmed -> confirmed;
            case ConfirmResult.NotReserved notReserved ->
                    throw new AssertionError("expected Confirmed but got " + notReserved);
            case ConfirmResult.AccountNotFound accountNotFound ->
                    throw new AssertionError("expected Confirmed but got " + accountNotFound);
        };
    }

    private static ReleaseResult.Released releasedResult(ReleaseResult result) {
        return switch (result) {
            case ReleaseResult.Released released -> released;
            case ReleaseResult.NothingToRelease nothingToRelease ->
                    throw new AssertionError("expected Released but got " + nothingToRelease);
        };
    }
}
