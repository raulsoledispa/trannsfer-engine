package org.bank.orchestrator.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Currency;
import org.bank.orchestrator.application.CreateTransferResult;
import org.bank.orchestrator.application.CreateTransferUseCase;
import org.bank.orchestrator.application.GetTransferResult;
import org.bank.orchestrator.application.GetTransferUseCase;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferStatus;
import org.bank.orchestrator.infrastructure.event.SseTransferEventPublisher;
import org.bank.orchestrator.infrastructure.trace.TraceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransactionResourceTest {

    private CreateTransferUseCase createTransferUseCase;
    private GetTransferUseCase getTransferUseCase;
    private TransactionResource resource;

    @BeforeEach
    void setUp() {
        createTransferUseCase = mock(CreateTransferUseCase.class);
        getTransferUseCase = mock(GetTransferUseCase.class);
        TraceContext traceContext = new TraceContext();
        traceContext.setTraceId("trace-1");
        resource = new TransactionResource(
                createTransferUseCase, getTransferUseCase, new SseTransferEventPublisher(), traceContext);
    }

    @Test
    void givenAValidTransactionRequest_whenCreatingATransfer_thenItReturnsCreatedTransaction() {
        Transfer transfer = transfer(TransferStatus.COMPLETED);
        when(createTransferUseCase.createTransfer(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new CreateTransferResult.Completed(transfer));

        var response = resource.createTransaction(
                new CreateTransactionRequest("source-account", "target-account", new BigDecimal("25.00"), "USD"), "transaction-1");

        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(response.getEntity())
                .isEqualTo(new TransactionResponse(
                        "transaction-1", "source-account", "target-account", new BigDecimal("25.00"), "USD", "COMPLETED"));
    }

    @Test
    void givenAnUnknownTransaction_whenGettingATransfer_thenItReturnsNotFound() {
        TransactionId transactionId = new TransactionId("missing-transaction");
        when(getTransferUseCase.getTransfer(transactionId)).thenReturn(new GetTransferResult.NotFound(transactionId));

        var response = resource.getTransaction(transactionId.value());

        assertThat(response.getStatus()).isEqualTo(404);
    }

    @Test
    void givenAMalformedTransactionRequest_whenCreatingATransfer_thenItIsRejectedAsBadRequest() {
        var mapper = new IllegalArgumentExceptionMapper();

        assertThatThrownBy(() -> resource.createTransaction(
                        new CreateTransactionRequest(null, "target-account", new BigDecimal("25.00"), "USD"), "transaction-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .satisfies(exception -> assertThat(mapper.toResponse((IllegalArgumentException) exception).getStatus())
                        .isEqualTo(400));
    }

    @Test
    void givenAZeroAmount_whenCreatingATransfer_thenItIsRejectedAsBadRequestWithoutCallingTheUseCase() {
        var mapper = new IllegalArgumentExceptionMapper();

        assertThatThrownBy(() -> resource.createTransaction(
                        new CreateTransactionRequest("source-account", "target-account", BigDecimal.ZERO, "USD"), "transaction-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .satisfies(exception -> assertThat(mapper.toResponse((IllegalArgumentException) exception).getStatus())
                        .isEqualTo(400));
        verifyNoInteractions(createTransferUseCase);
    }

    @Test
    void givenNoIdempotencyKey_whenCreatingATransfer_thenItIsRejectedAsBadRequestWithoutCallingTheUseCase() {
        var mapper = new IllegalArgumentExceptionMapper();

        assertThatThrownBy(() -> resource.createTransaction(
                        new CreateTransactionRequest("source-account", "target-account", new BigDecimal("25.00"), "USD"), null))
                .isInstanceOf(IllegalArgumentException.class)
                .satisfies(exception -> assertThat(mapper.toResponse((IllegalArgumentException) exception).getStatus())
                        .isEqualTo(400));
        verifyNoInteractions(createTransferUseCase);
    }

    @Test
    void givenAnExistingTransferResult_whenCreatingATransfer_thenItReturnsOk() {
        Transfer transfer = transfer(TransferStatus.COMPLETED);
        when(createTransferUseCase.createTransfer(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new CreateTransferResult.Existing(transfer));

        var response = resource.createTransaction(
                new CreateTransactionRequest("source-account", "target-account", new BigDecimal("25.00"), "USD"), "transaction-1");

        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void givenTheLedgerIsUnavailable_whenCreatingATransfer_thenItReturnsAFriendlyServiceUnavailableResponse() {
        Transfer transfer = transfer(TransferStatus.LEDGER_UNAVAILABLE);
        when(createTransferUseCase.createTransfer(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new CreateTransferResult.LedgerUnavailable(transfer));

        var response = resource.createTransaction(
                new CreateTransactionRequest("source-account", "target-account", new BigDecimal("25.00"), "USD"), "transaction-1");

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getEntity())
                .isEqualTo(new ApiError(
                        "LEDGER_UNAVAILABLE",
                        "No pudimos procesar la transferencia en este momento. No se confirmó ningún movimiento.",
                        "transaction-1",
                        "trace-1"));
    }

    private static Transfer transfer(TransferStatus status) {
        return Transfer.reconstitute(
                new TransactionId("transaction-1"),
                new AccountId("source-account"),
                new AccountId("target-account"),
                new Money(new BigDecimal("25.00"), Currency.getInstance("USD")),
                status);
    }
}
