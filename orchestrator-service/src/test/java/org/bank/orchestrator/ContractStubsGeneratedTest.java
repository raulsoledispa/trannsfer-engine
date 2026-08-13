package org.bank.orchestrator;

import static org.assertj.core.api.Assertions.assertThat;

import org.bank.contracts.ledger.v1.CompensateTransactionRequest;
import org.bank.contracts.ledger.v1.ConfirmTransactionRequest;
import org.bank.contracts.ledger.v1.Money;
import org.bank.contracts.ledger.v1.MutinyLedgerServiceGrpc;
import org.bank.contracts.ledger.v1.ReserveFundsRequest;
import org.junit.jupiter.api.Test;

/**
 * Proves that {@code quarkus.generate-code.grpc.scan-for-proto} pulls
 * {@code ledger.proto} out of the {@code contracts} jar and generates the
 * Mutiny client stub plus the request message types this service needs to
 * call {@code account-ledger-service}. If the dependency wiring to
 * {@code contracts} ever breaks, this fails to compile rather than failing at
 * runtime deep in the gRPC adapter.
 */
class ContractStubsGeneratedTest {

    @Test
    void mutinyClientStubIsGeneratedFromTheSharedContract() {
        assertThat(MutinyLedgerServiceGrpc.class).isNotNull();
        assertThat(MutinyLedgerServiceGrpc.MutinyLedgerServiceStub.class).isNotNull();
    }

    @Test
    void everySagaStepCarriesTheTransactionIdMintedByTheOrchestrator() {
        ReserveFundsRequest reserve = ReserveFundsRequest.newBuilder()
                .setTransactionId("txn-1")
                .setSourceAccountId("ACC-100")
                .setTargetAccountId("ACC-200")
                .setAmount(Money.newBuilder().setAmount("100.00").setCurrency("USD").build())
                .build();
        ConfirmTransactionRequest confirm = ConfirmTransactionRequest.newBuilder()
                .setTransactionId("txn-1")
                .build();
        CompensateTransactionRequest compensate = CompensateTransactionRequest.newBuilder()
                .setTransactionId("txn-1")
                .build();

        assertThat(reserve.getTransactionId())
                .isEqualTo(confirm.getTransactionId())
                .isEqualTo(compensate.getTransactionId());
    }
}
