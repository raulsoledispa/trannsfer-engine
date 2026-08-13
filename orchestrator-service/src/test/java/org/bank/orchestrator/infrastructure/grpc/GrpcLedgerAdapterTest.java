package org.bank.orchestrator.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.grpc.Status;
import io.smallrye.mutiny.Uni;
import java.math.BigDecimal;
import java.util.Currency;
import org.bank.contracts.ledger.v1.LedgerService;
import org.bank.orchestrator.application.LedgerTransportFailure;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;
import org.junit.jupiter.api.Test;

class GrpcLedgerAdapterTest {

    @Test
    void givenAnUnavailableGrpcLedger_whenReservingFunds_thenItRaisesATransportFailure() {
        LedgerService ledgerService = mock(LedgerService.class);
        when(ledgerService.reserveFunds(any())).thenReturn(Uni.createFrom().failure(Status.UNAVAILABLE.asRuntimeException()));
        GrpcLedgerAdapter adapter = new GrpcLedgerAdapter(ledgerService);

        assertThatThrownBy(() -> adapter.reserveFunds(
                        new TransactionId("transaction-1"),
                        new AccountId("source-account"),
                        new AccountId("target-account"),
                        new Money(new BigDecimal("25.00"), Currency.getInstance("USD"))))
                .isInstanceOf(LedgerTransportFailure.class)
                .hasCauseInstanceOf(io.grpc.StatusRuntimeException.class)
                .satisfies(failure -> assertThat(((io.grpc.StatusRuntimeException) failure.getCause())
                                .getStatus()
                                .getCode())
                        .isEqualTo(Status.Code.UNAVAILABLE));
    }

    @Test
    void givenAnOpenCircuit_whenFallingBackFromConfirmation_thenItRaisesALedgerTransportFailure() {
        GrpcLedgerAdapter adapter = new GrpcLedgerAdapter(mock(LedgerService.class));

        assertThatThrownBy(() -> adapter.confirmFallback(new TransactionId("transaction-1")))
                .isInstanceOf(LedgerTransportFailure.class)
                .hasMessage("ledger confirm request failed after resilience policy");
    }
}
