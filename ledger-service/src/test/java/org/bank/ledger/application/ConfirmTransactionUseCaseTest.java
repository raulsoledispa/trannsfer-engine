package org.bank.ledger.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.smallrye.mutiny.Uni;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.Optional;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.application.port.out.ReservationLookup;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.ConfirmResult;
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.ReserveResult;
import org.bank.ledger.domain.TransactionId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfirmTransactionUseCaseTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final AccountId SOURCE_ID = new AccountId("ACC-100");
    private static final AccountId TARGET_ID = new AccountId("ACC-200");

    private AccountRepository repository;
    private ConfirmTransactionUseCase useCase;

    @BeforeEach
    void setUp() {
        repository = mock(AccountRepository.class);
        useCase = new ConfirmTransactionUseCase(repository);
    }

    private static Money usd(String amount) {
        return new Money(new BigDecimal(amount), USD);
    }

    private static Account reservedAccount(ReserveResult result) {
        return switch (result) {
            case ReserveResult.Reserved reserved -> reserved.account();
            default -> throw new AssertionError("expected Reserved but got " + result);
        };
    }

    @Test
    void givenAReservedTransaction_whenConfirming_thenTheSourceIsDebitedAndTheTargetCreditedWithTheReservedAmount() {
        TransactionId transactionId = new TransactionId("txn-1");
        Account source = reservedAccount(
                Account.open(SOURCE_ID, usd("1000.00")).reserve(transactionId, usd("100.00")));
        Account target = Account.open(TARGET_ID, usd("500.00"));
        ReservationRecord pendingReservation = new ReservationRecord(
                transactionId, SOURCE_ID, TARGET_ID, usd("100.00"), ReservationStatus.PENDING);
        when(repository.findPairByTransactionForUpdate(transactionId))
                .thenReturn(Uni.createFrom()
                        .item(Optional.of(new ReservationLookup(pendingReservation, new AccountPair(source, target)))));
        when(repository.save(any(), any())).thenReturn(Uni.createFrom().voidItem());
        ConfirmTransactionCommand command = new ConfirmTransactionCommand(transactionId);

        ConfirmResult result = useCase.confirmTransaction(command).await().indefinitely();

        assertThat(result).isInstanceOf(ConfirmResult.Confirmed.class);
        ConfirmResult.Confirmed confirmed = (ConfirmResult.Confirmed) result;
        assertThat(confirmed.confirmedAmount()).isEqualTo(usd("100.00"));
        assertThat(confirmed.account().available()).isEqualTo(usd("900.00"));
        assertThat(confirmed.account().total()).isEqualTo(usd("900.00"));
        verify(repository).save(
                argThat((AccountPair pair) ->
                        pair.source().total().equals(usd("900.00")) && pair.target().available().equals(usd("600.00"))),
                argThat((ReservationRecord reservation) ->
                        reservation.transactionId().equals(transactionId)
                                && reservation.status() == ReservationStatus.CONFIRMED
                                && reservation.amount().equals(usd("100.00"))));
    }

    @Test
    void givenAnAlreadyConfirmedTransaction_whenConfirmingAgain_thenConfirmedIsReturnedIdempotentlyWithoutSaving() {
        TransactionId transactionId = new TransactionId("txn-1");
        Account source = Account.open(SOURCE_ID, usd("900.00"));
        Account target = Account.open(TARGET_ID, usd("600.00"));
        ReservationRecord alreadyConfirmed = new ReservationRecord(
                transactionId, SOURCE_ID, TARGET_ID, usd("100.00"), ReservationStatus.CONFIRMED);
        when(repository.findPairByTransactionForUpdate(transactionId))
                .thenReturn(Uni.createFrom()
                        .item(Optional.of(new ReservationLookup(alreadyConfirmed, new AccountPair(source, target)))));
        ConfirmTransactionCommand command = new ConfirmTransactionCommand(transactionId);

        ConfirmResult result = useCase.confirmTransaction(command).await().indefinitely();

        assertThat(result).isEqualTo(new ConfirmResult.Confirmed(source, transactionId, usd("100.00")));
        verify(repository, never()).save(any(), any());
    }

    @Test
    void givenAnUnknownTransaction_whenConfirming_thenNotReservedIsReturned() {
        TransactionId unknown = new TransactionId("txn-unknown");
        when(repository.findPairByTransactionForUpdate(unknown))
                .thenReturn(Uni.createFrom().item(Optional.empty()));
        ConfirmTransactionCommand command = new ConfirmTransactionCommand(unknown);

        ConfirmResult result = useCase.confirmTransaction(command).await().indefinitely();

        assertThat(result).isEqualTo(new ConfirmResult.NotReserved(unknown));
        verify(repository, never()).save(any(), any());
    }
}
