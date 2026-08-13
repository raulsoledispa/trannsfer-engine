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
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.ReleaseResult;
import org.bank.ledger.domain.ReserveResult;
import org.bank.ledger.domain.TransactionId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CompensateTransactionUseCaseTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final AccountId SOURCE_ID = new AccountId("ACC-100");
    private static final AccountId TARGET_ID = new AccountId("ACC-200");

    private AccountRepository repository;
    private CompensateTransactionUseCase useCase;

    @BeforeEach
    void setUp() {
        repository = mock(AccountRepository.class);
        useCase = new CompensateTransactionUseCase(repository);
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
    void givenAReservedTransaction_whenCompensating_thenTheSourceAvailableBalanceIsRestored() {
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
        CompensateTransactionCommand command = new CompensateTransactionCommand(transactionId);

        ReleaseResult result = useCase.compensateTransaction(command).await().indefinitely();

        assertThat(result).isInstanceOf(ReleaseResult.Released.class);
        ReleaseResult.Released released = (ReleaseResult.Released) result;
        assertThat(released.account().available()).isEqualTo(usd("1000.00"));
        verify(repository).save(
                argThat((AccountPair pair) ->
                        pair.source().available().equals(usd("1000.00")) && pair.target().available().equals(usd("500.00"))),
                argThat((ReservationRecord reservation) ->
                        reservation.transactionId().equals(transactionId)
                                && reservation.status() == ReservationStatus.COMPENSATED
                                && reservation.amount().equals(usd("100.00"))));
    }

    @Test
    void givenAnAlreadyConfirmedTransaction_whenCompensating_thenNothingToCompensateIsReturned() {
        TransactionId unknown = new TransactionId("txn-unknown");
        when(repository.findPairByTransactionForUpdate(unknown))
                .thenReturn(Uni.createFrom().item(Optional.empty()));
        CompensateTransactionCommand command = new CompensateTransactionCommand(unknown);

        ReleaseResult result = useCase.compensateTransaction(command).await().indefinitely();

        assertThat(result).isEqualTo(new ReleaseResult.NothingToRelease(unknown));
        verify(repository, never()).save(any(), any());
    }
}
