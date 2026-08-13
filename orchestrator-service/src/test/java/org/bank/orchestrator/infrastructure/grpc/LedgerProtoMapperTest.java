package org.bank.orchestrator.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Currency;
import org.bank.contracts.ledger.v1.InsufficientFunds;
import org.bank.contracts.ledger.v1.ReserveFundsResponse;
import org.bank.contracts.ledger.v1.Reserved;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.ReserveOutcome;
import org.bank.orchestrator.domain.TransactionId;
import org.junit.jupiter.api.Test;

class LedgerProtoMapperTest {

    @Test
    void givenAReserveRequest_whenMappingItToProto_thenItKeepsTheBusinessValues() {
        var request = LedgerProtoMapper.reserveRequest(
                new TransactionId("transaction-1"),
                new AccountId("source-account"),
                new AccountId("target-account"),
                money("25.00"));

        assertThat(request.getTransactionId()).isEqualTo("transaction-1");
        assertThat(request.getSourceAccountId()).isEqualTo("source-account");
        assertThat(request.getTargetAccountId()).isEqualTo("target-account");
        assertThat(request.getAmount().getAmount()).isEqualTo("25.00");
        assertThat(request.getAmount().getCurrency()).isEqualTo("USD");
    }

    @Test
    void givenAnInsufficientFundsOneof_whenMappingAReserveResponse_thenItReturnsTheBusinessRejection() {
        ReserveFundsResponse response = ReserveFundsResponse.newBuilder()
                .setInsufficientFunds(InsufficientFunds.newBuilder()
                        .setAvailable(protoMoney("10.00"))
                        .setRequested(protoMoney("25.00")))
                .build();

        ReserveOutcome outcome = LedgerProtoMapper.toReserveOutcome(response);

        assertThat(outcome).isEqualTo(new ReserveOutcome.InsufficientFunds(money("10.00"), money("25.00")));
    }

    @Test
    void givenAReservedOneof_whenMappingAReserveResponse_thenItReturnsTheBusinessSuccess() {
        ReserveFundsResponse response = ReserveFundsResponse.newBuilder()
                .setReserved(Reserved.newBuilder()
                        .setTransactionId("transaction-1")
                        .setReservedAmount(protoMoney("25.00")))
                .build();

        ReserveOutcome outcome = LedgerProtoMapper.toReserveOutcome(response);

        assertThat(outcome).isEqualTo(new ReserveOutcome.Reserved(new TransactionId("transaction-1"), money("25.00")));
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount), Currency.getInstance("USD"));
    }

    private static org.bank.contracts.ledger.v1.Money protoMoney(String amount) {
        return org.bank.contracts.ledger.v1.Money.newBuilder().setAmount(amount).setCurrency("USD").build();
    }
}
