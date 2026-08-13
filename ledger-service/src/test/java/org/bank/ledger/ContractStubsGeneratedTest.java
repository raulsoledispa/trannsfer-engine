package org.bank.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.bank.contracts.ledger.v1.Money;
import org.bank.contracts.ledger.v1.MutinyLedgerServiceGrpc;
import org.bank.contracts.ledger.v1.ReserveFundsRequest;
import org.bank.contracts.ledger.v1.ReserveFundsResponse;
import org.bank.contracts.ledger.v1.Reserved;
import org.junit.jupiter.api.Test;

/**
 * Proves that {@code quarkus.generate-code.grpc.scan-for-proto} actually pulls
 * {@code ledger.proto} out of the {@code contracts} jar and generates the
 * Mutiny stub plus the message types on this module's classpath. If the
 * dependency wiring to {@code contracts} ever breaks, this fails to compile
 * rather than failing at runtime deep in an adapter.
 */
class ContractStubsGeneratedTest {

    @Test
    void mutinyStubIsGeneratedFromTheSharedContract() {
        assertThat(MutinyLedgerServiceGrpc.class).isNotNull();
        assertThat(MutinyLedgerServiceGrpc.MutinyLedgerServiceStub.class).isNotNull();
    }

    @Test
    void reserveFundsResponseCarriesBusinessOutcomesAsAOneofNotAStatus() {
        ReserveFundsResponse response = ReserveFundsResponse.newBuilder()
                .setReserved(Reserved.newBuilder()
                        .setTransactionId("txn-1")
                        .setReservedAmount(Money.newBuilder().setAmount("100.00").setCurrency("USD").build())
                        .setAvailableBalance(Money.newBuilder().setAmount("900.00").setCurrency("USD").build())
                        .build())
                .build();

        assertThat(response.getOutcomeCase()).isEqualTo(ReserveFundsResponse.OutcomeCase.RESERVED);
        assertThat(response.getReserved().getReservedAmount().getAmount()).isEqualTo("100.00");
    }

    @Test
    void moneyCrossesTheWireAsADecimalStringNeverAFloat() {
        ReserveFundsRequest request = ReserveFundsRequest.newBuilder()
                .setTransactionId("txn-1")
                .setSourceAccountId("ACC-100")
                .setTargetAccountId("ACC-200")
                .setAmount(Money.newBuilder().setAmount("1000.00").setCurrency("USD").build())
                .build();

        assertThat(request.getAmount().getAmount()).isEqualTo("1000.00");
    }
}
