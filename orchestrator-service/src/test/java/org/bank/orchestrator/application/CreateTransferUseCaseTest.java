package org.bank.orchestrator.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Currency;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.AuditFailureCode;
import org.bank.orchestrator.domain.AuditOutcome;
import org.bank.orchestrator.domain.ConfirmOutcome;
import org.bank.orchestrator.domain.LedgerPort;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.ReserveOutcome;
import org.bank.orchestrator.domain.SagaStep;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.TraceId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferAuditEvent;
import org.bank.orchestrator.domain.TransferCreation;
import org.bank.orchestrator.domain.TransferRepository;
import org.bank.orchestrator.domain.TransferStatus;
import org.bank.orchestrator.domain.TransactionEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class CreateTransferUseCaseTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final AccountId SOURCE_ACCOUNT_ID = new AccountId("ACC-100");
    private static final AccountId TARGET_ACCOUNT_ID = new AccountId("ACC-200");

    private LedgerPort ledgerPort;
    private TransferRepository transferRepository;
    private TransactionEventPublisher transactionEventPublisher;
    private CreateTransferUseCase useCase;

    @BeforeEach
    void setUp() {
        ledgerPort = mock(LedgerPort.class);
        transferRepository = mock(TransferRepository.class);
        transactionEventPublisher = mock(TransactionEventPublisher.class);
        useCase = new CreateTransferUseCase(
                ledgerPort, transferRepository, transactionEventPublisher, new TransferAuditEventFactory());
        when(transferRepository.createIfAbsent(any(), any())).thenReturn(new TransferCreation.Created());
    }

    @Test
    void givenSuccessfulLedgerResponses_whenCreatingATransfer_thenItPersistsPendingReservedAndCompletedUsingOneTransactionId() {
        givenReservationSucceeds();
        when(ledgerPort.confirmTransaction(any()))
                .thenAnswer(invocation -> new ConfirmOutcome.Confirmed(invocation.getArgument(0)));

        CreateTransferResult result = useCase.createTransfer(new CreateTransferCommand(
                new TransactionId("transaction-1"),
                SOURCE_ACCOUNT_ID,
                TARGET_ACCOUNT_ID,
                usd("100.00"),
                new TraceId("trace-1")));

        assertThat(result).isInstanceOf(CreateTransferResult.Completed.class);
        assertThat(((CreateTransferResult.Completed) result).transfer().status())
                .isEqualTo(TransferStatus.COMPLETED);

        InOrder ordered = inOrder(transferRepository, ledgerPort, transactionEventPublisher);
        ordered.verify(transferRepository).createIfAbsent(hasStatus(TransferStatus.PENDING), any());
        ordered.verify(transactionEventPublisher).publish(hasStatus(TransferStatus.PENDING));
        ordered.verify(ledgerPort).reserveFunds(any(), eq(SOURCE_ACCOUNT_ID), eq(TARGET_ACCOUNT_ID), eq(usd("100.00")));
        ordered.verify(transferRepository).save(hasStatus(TransferStatus.RESERVED), any());
        ordered.verify(transactionEventPublisher).publish(hasStatus(TransferStatus.RESERVED));
        ordered.verify(ledgerPort).confirmTransaction(any());
        ordered.verify(transferRepository).save(hasStatus(TransferStatus.COMPLETED), any());
        ordered.verify(transactionEventPublisher).publish(hasStatus(TransferStatus.COMPLETED));

        ArgumentCaptor<TransactionId> reservedTransactionId = ArgumentCaptor.forClass(TransactionId.class);
        ArgumentCaptor<TransactionId> confirmedTransactionId = ArgumentCaptor.forClass(TransactionId.class);
        org.mockito.Mockito.verify(ledgerPort)
                .reserveFunds(reservedTransactionId.capture(), eq(SOURCE_ACCOUNT_ID), eq(TARGET_ACCOUNT_ID), eq(usd("100.00")));
        org.mockito.Mockito.verify(ledgerPort).confirmTransaction(confirmedTransactionId.capture());
        assertThat(confirmedTransactionId.getValue()).isEqualTo(reservedTransactionId.getValue());
    }

    @Test
    void givenInsufficientFunds_whenCreatingATransfer_thenItPersistsRejectedAndDoesNotConfirmOrCompensate() {
        when(ledgerPort.reserveFunds(any(), eq(SOURCE_ACCOUNT_ID), eq(TARGET_ACCOUNT_ID), any()))
                .thenReturn(new ReserveOutcome.InsufficientFunds(usd("50.00"), usd("100.00")));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isInstanceOf(CreateTransferResult.Rejected.class);
        assertPersistedStatuses(TransferStatus.REJECTED);
        verify(ledgerPort, never()).confirmTransaction(any());
        verify(ledgerPort, never()).compensateTransaction(any());
    }

    @Test
    void givenAnUnknownAccount_whenCreatingATransfer_thenItPersistsRejectedAndDoesNotConfirmOrCompensate() {
        when(ledgerPort.reserveFunds(any(), eq(SOURCE_ACCOUNT_ID), eq(TARGET_ACCOUNT_ID), any()))
                .thenReturn(new ReserveOutcome.AccountNotFound(TARGET_ACCOUNT_ID));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isInstanceOf(CreateTransferResult.Rejected.class);
        assertPersistedStatuses(TransferStatus.REJECTED);
        verify(ledgerPort, never()).confirmTransaction(any());
        verify(ledgerPort, never()).compensateTransaction(any());
    }

    @Test
    void givenConfirmationIsNotReserved_whenCreatingATransfer_thenItCompensatesAndPersistsCancelledCompensated() {
        givenReservationSucceeds();
        when(ledgerPort.confirmTransaction(any()))
                .thenAnswer(invocation -> new ConfirmOutcome.NotReserved(invocation.getArgument(0)));
        when(ledgerPort.compensateTransaction(any()))
                .thenAnswer(invocation -> new org.bank.orchestrator.domain.CompensateOutcome.Compensated(invocation.getArgument(0)));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isInstanceOf(CreateTransferResult.CancelledCompensated.class);
        assertPersistedStatuses(TransferStatus.RESERVED, TransferStatus.RESERVED, TransferStatus.CANCELLED_COMPENSATED);
        verify(ledgerPort).compensateTransaction(any());
    }

    @Test
    void givenConfirmationCannotFindAnAccount_whenCreatingATransfer_thenItCompensatesAndPersistsCancelledCompensated() {
        givenReservationSucceeds();
        when(ledgerPort.confirmTransaction(any()))
                .thenReturn(new ConfirmOutcome.AccountNotFound(SOURCE_ACCOUNT_ID));
        when(ledgerPort.compensateTransaction(any()))
                .thenAnswer(invocation -> new org.bank.orchestrator.domain.CompensateOutcome.Compensated(invocation.getArgument(0)));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isInstanceOf(CreateTransferResult.CancelledCompensated.class);
        assertPersistedStatuses(TransferStatus.RESERVED, TransferStatus.RESERVED, TransferStatus.CANCELLED_COMPENSATED);
    }

    @Test
    void givenConfirmationHasATransportFailure_whenCreatingATransfer_thenItCompensatesAndPersistsCancelledCompensated() {
        givenReservationSucceeds();
        when(ledgerPort.confirmTransaction(any())).thenThrow(new LedgerTransportFailure("ledger unavailable"));
        when(ledgerPort.compensateTransaction(any()))
                .thenAnswer(invocation -> new org.bank.orchestrator.domain.CompensateOutcome.Compensated(invocation.getArgument(0)));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isInstanceOf(CreateTransferResult.CancelledCompensated.class);
        assertPersistedStatuses(TransferStatus.RESERVED, TransferStatus.RESERVED, TransferStatus.CANCELLED_COMPENSATED);
    }

    @Test
    void givenCompensationReturnsNothingToCompensate_whenCreatingATransfer_thenItPersistsCancelledCompensated() {
        givenReservationSucceeds();
        when(ledgerPort.confirmTransaction(any()))
                .thenAnswer(invocation -> new ConfirmOutcome.NotReserved(invocation.getArgument(0)));
        when(ledgerPort.compensateTransaction(any()))
                .thenAnswer(invocation -> new org.bank.orchestrator.domain.CompensateOutcome.NothingToCompensate(invocation.getArgument(0)));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isInstanceOf(CreateTransferResult.CancelledCompensated.class);
        assertPersistedStatuses(TransferStatus.RESERVED, TransferStatus.RESERVED, TransferStatus.CANCELLED_COMPENSATED);
    }

    @Test
    void givenCompensationHasATransportFailure_whenCreatingATransfer_thenItPersistsCompensationFailed() {
        givenReservationSucceeds();
        when(ledgerPort.confirmTransaction(any()))
                .thenAnswer(invocation -> new ConfirmOutcome.NotReserved(invocation.getArgument(0)));
        when(ledgerPort.compensateTransaction(any())).thenThrow(new LedgerTransportFailure("ledger unavailable"));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isInstanceOf(CreateTransferResult.CompensationFailed.class);
        assertPersistedStatuses(TransferStatus.RESERVED, TransferStatus.RESERVED, TransferStatus.COMPENSATION_FAILED);
        verify(transactionEventPublisher).publish(hasStatus(TransferStatus.COMPENSATION_FAILED));
    }

    @Test
    void givenTheLedgerIsUnavailableWhenReserving_whenCreatingATransfer_thenItRecordsTheOutageAndReturnsLedgerUnavailable() {
        when(ledgerPort.reserveFunds(any(), any(), any(), any()))
                .thenThrow(new LedgerTransportFailure("ledger unavailable"));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isInstanceOf(CreateTransferResult.LedgerUnavailable.class);
        CreateTransferResult.LedgerUnavailable unavailable = (CreateTransferResult.LedgerUnavailable) result;
        assertThat(unavailable.transfer().status()).isEqualTo(TransferStatus.LEDGER_UNAVAILABLE);
        verify(transferRepository).save(
                hasStatus(TransferStatus.LEDGER_UNAVAILABLE),
                org.mockito.ArgumentMatchers.argThat((TransferAuditEvent event) ->
                        event.step() == SagaStep.RESERVE
                                && event.outcome() == AuditOutcome.TRANSPORT_FAILURE
                                && event.failureCode().equals(java.util.Optional.of(AuditFailureCode.LEDGER_UNAVAILABLE))));
    }

    @Test
    void givenAnExistingTransferForTheSameInstruction_whenCreatingATransfer_thenItIsReturnedWithoutCallingTheLedger() {
        Transfer existing = Transfer.reconstitute(
                new TransactionId("transaction-1"), SOURCE_ACCOUNT_ID, TARGET_ACCOUNT_ID, usd("100.00"), TransferStatus.COMPLETED);
        when(transferRepository.createIfAbsent(any(), any())).thenReturn(new TransferCreation.AlreadyExists(existing));

        CreateTransferResult result = useCase.createTransfer(command());

        assertThat(result).isEqualTo(new CreateTransferResult.Existing(existing));
        verify(ledgerPort, never()).reserveFunds(any(), any(), any(), any());
        verify(transferRepository, never()).save(any(), any());
        verifyNoInteractions(transactionEventPublisher);
    }

    @Test
    void givenAnExistingTransferForADifferentInstruction_whenCreatingATransfer_thenTheIdempotencyKeyIsRejected() {
        TransactionId transactionId = new TransactionId("transaction-1");
        Transfer existing = Transfer.reconstitute(
                transactionId, SOURCE_ACCOUNT_ID, TARGET_ACCOUNT_ID, usd("100.00"), TransferStatus.COMPLETED);
        when(transferRepository.createIfAbsent(any(), any())).thenReturn(new TransferCreation.AlreadyExists(existing));
        CreateTransferCommand conflicting = new CreateTransferCommand(
                transactionId, SOURCE_ACCOUNT_ID, TARGET_ACCOUNT_ID, usd("101.00"), new TraceId("trace-1"));

        assertThatThrownBy(() -> useCase.createTransfer(conflicting))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("transactionId transaction-1 is already associated with another transfer");
        verifyNoInteractions(ledgerPort, transactionEventPublisher);
        verify(transferRepository, never()).save(any(), any());
    }

    private void givenReservationSucceeds() {
        when(ledgerPort.reserveFunds(any(), eq(SOURCE_ACCOUNT_ID), eq(TARGET_ACCOUNT_ID), any()))
                .thenAnswer(invocation -> new ReserveOutcome.Reserved(
                        invocation.getArgument(0), invocation.getArgument(3)));
    }

    private void assertPersistedStatuses(TransferStatus... statuses) {
        ArgumentCaptor<Transfer> transfers = ArgumentCaptor.forClass(Transfer.class);
        verify(transferRepository, org.mockito.Mockito.times(statuses.length)).save(transfers.capture(), any());
        assertThat(transfers.getAllValues()).extracting(Transfer::status).containsExactly(statuses);
    }

    private static CreateTransferCommand command() {
        return new CreateTransferCommand(
                new TransactionId("transaction-1"),
                SOURCE_ACCOUNT_ID,
                TARGET_ACCOUNT_ID,
                usd("100.00"),
                new TraceId("trace-1"));
    }

    private static Transfer hasStatus(TransferStatus status) {
        return org.mockito.ArgumentMatchers.argThat(transfer -> transfer.status() == status);
    }

    private static Money usd(String amount) {
        return new Money(new BigDecimal(amount), USD);
    }
}
