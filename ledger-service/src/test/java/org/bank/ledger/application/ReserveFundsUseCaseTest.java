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
import java.util.Map;
import java.util.Set;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.ReserveResult;
import org.bank.ledger.domain.TransactionId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReserveFundsUseCaseTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final AccountId SOURCE_ID = new AccountId("ACC-100");
    private static final AccountId TARGET_ID = new AccountId("ACC-200");

    private AccountRepository repository;
    private ReserveFundsUseCase useCase;

    @BeforeEach
    void setUp() {
        repository = mock(AccountRepository.class);
        useCase = new ReserveFundsUseCase(repository);
    }

    private static Money usd(String amount) {
        return new Money(new BigDecimal(amount), USD);
    }

    @Test
    void givenBothAccountsExistAndFundsAreSufficient_whenReservingFunds_thenTheSourceIsReservedAndBothAccountsArePersisted() {
        Account source = Account.open(SOURCE_ID, usd("1000.00"));
        Account target = Account.open(TARGET_ID, usd("500.00"));
        when(repository.findForUpdate(Set.of(SOURCE_ID, TARGET_ID)))
                .thenReturn(Uni.createFrom().item(Map.of(SOURCE_ID, source, TARGET_ID, target)));
        when(repository.save(any(), any())).thenReturn(Uni.createFrom().voidItem());
        TransactionId transactionId = new TransactionId("txn-1");
        ReserveFundsCommand command =
                new ReserveFundsCommand(transactionId, SOURCE_ID, TARGET_ID, usd("100.00"));

        ReserveResult result = useCase.reserveFunds(command).await().indefinitely();

        assertThat(result).isInstanceOf(ReserveResult.Reserved.class);
        ReserveResult.Reserved reserved = (ReserveResult.Reserved) result;
        assertThat(reserved.account().available()).isEqualTo(usd("900.00"));
        verify(repository).save(
                argThat((AccountPair pair) ->
                        pair.source().available().equals(usd("900.00")) && pair.target().equals(target)),
                argThat((ReservationRecord reservation) ->
                        reservation.transactionId().equals(transactionId)
                                && reservation.status() == ReservationStatus.PENDING
                                && reservation.amount().equals(usd("100.00"))));
    }

    @Test
    void givenAnInsufficientAvailableBalance_whenReservingFunds_thenInsufficientFundsIsReturnedAndNothingIsPersisted() {
        Account source = Account.open(SOURCE_ID, usd("50.00"));
        Account target = Account.open(TARGET_ID, usd("500.00"));
        when(repository.findForUpdate(Set.of(SOURCE_ID, TARGET_ID)))
                .thenReturn(Uni.createFrom().item(Map.of(SOURCE_ID, source, TARGET_ID, target)));
        ReserveFundsCommand command =
                new ReserveFundsCommand(new TransactionId("txn-1"), SOURCE_ID, TARGET_ID, usd("100.00"));

        ReserveResult result = useCase.reserveFunds(command).await().indefinitely();

        assertThat(result).isEqualTo(new ReserveResult.InsufficientFunds(usd("50.00"), usd("100.00")));
        verify(repository, never()).save(any(), any());
    }

    @Test
    void givenAMissingTargetAccount_whenReservingFunds_thenAccountNotFoundNamesTheMissingAccount() {
        Account source = Account.open(SOURCE_ID, usd("1000.00"));
        when(repository.findForUpdate(Set.of(SOURCE_ID, TARGET_ID)))
                .thenReturn(Uni.createFrom().item(Map.of(SOURCE_ID, source)));
        ReserveFundsCommand command =
                new ReserveFundsCommand(new TransactionId("txn-1"), SOURCE_ID, TARGET_ID, usd("100.00"));

        ReserveResult result = useCase.reserveFunds(command).await().indefinitely();

        assertThat(result).isEqualTo(new ReserveResult.AccountNotFound(TARGET_ID));
        verify(repository, never()).save(any(), any());
    }

    @Test
    void givenTwoAccountIds_whenReservingFunds_thenBothAreLockedBeforeEitherIsModified() {
        Account source = Account.open(SOURCE_ID, usd("1000.00"));
        Account target = Account.open(TARGET_ID, usd("500.00"));
        when(repository.findForUpdate(any())).thenReturn(
                Uni.createFrom().item(Map.of(SOURCE_ID, source, TARGET_ID, target)));
        when(repository.save(any(), any())).thenReturn(Uni.createFrom().voidItem());
        ReserveFundsCommand command =
                new ReserveFundsCommand(new TransactionId("txn-1"), SOURCE_ID, TARGET_ID, usd("100.00"));

        useCase.reserveFunds(command).await().indefinitely();

        verify(repository).findForUpdate(Set.of(SOURCE_ID, TARGET_ID));
    }
}
