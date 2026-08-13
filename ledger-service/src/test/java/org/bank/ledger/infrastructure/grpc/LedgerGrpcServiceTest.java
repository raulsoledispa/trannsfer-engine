package org.bank.ledger.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.grpc.StatusRuntimeException;
import io.quarkus.grpc.GrpcClient;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.time.Duration;
import org.bank.contracts.ledger.v1.CompensateTransactionRequest;
import org.bank.contracts.ledger.v1.CompensateTransactionResponse;
import org.bank.contracts.ledger.v1.ConfirmTransactionRequest;
import org.bank.contracts.ledger.v1.ConfirmTransactionResponse;
import org.bank.contracts.ledger.v1.LedgerService;
import org.bank.contracts.ledger.v1.Money;
import org.bank.contracts.ledger.v1.ReserveFundsRequest;
import org.bank.contracts.ledger.v1.ReserveFundsResponse;
import org.bank.ledger.infrastructure.persistence.AccountEntity;
import org.hibernate.reactive.mutiny.Mutiny;
import org.junit.jupiter.api.Test;

@QuarkusTest
class LedgerGrpcServiceTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @GrpcClient("ledger")
    LedgerService ledgerService;

    @Inject
    Mutiny.SessionFactory sessionFactory;

    @Test
    void givenSufficientFunds_whenReservingAndConfirmingThroughGrpc_thenBusinessOutcomesAndBalancesAreReturned() {
        String transactionId = "grpc-confirm-transaction";
        seedAccounts("GRPC-CONFIRM-SOURCE", "1000.00", "GRPC-CONFIRM-TARGET", "500.00");

        ReserveFundsResponse reserved = await(ledgerService.reserveFunds(
                reserveRequest(transactionId, "GRPC-CONFIRM-SOURCE", "GRPC-CONFIRM-TARGET", "100.00")));
        ConfirmTransactionResponse confirmed = await(ledgerService.confirmTransaction(
                ConfirmTransactionRequest.newBuilder().setTransactionId(transactionId).build()));

        assertThat(reserved.getOutcomeCase()).isEqualTo(ReserveFundsResponse.OutcomeCase.RESERVED);
        assertThat(reserved.getReserved().getAvailableBalance().getAmount()).isEqualTo("900.00");
        assertThat(confirmed.getOutcomeCase()).isEqualTo(ConfirmTransactionResponse.OutcomeCase.CONFIRMED);
        assertThat(confirmed.getConfirmed().getSourceAvailable().getAmount()).isEqualTo("900.00");
    }

    @Test
    void givenInsufficientFunds_whenReservingThroughGrpc_thenTheBusinessRejectionIsAOneofNotAGrpcFailure() {
        seedAccounts("GRPC-INSUFFICIENT-SOURCE", "100.00", "GRPC-INSUFFICIENT-TARGET", "500.00");
        ReserveFundsResponse response = await(ledgerService.reserveFunds(
                reserveRequest("grpc-insufficient", "GRPC-INSUFFICIENT-SOURCE", "GRPC-INSUFFICIENT-TARGET", "9999.00")));

        assertThat(response.getOutcomeCase()).isEqualTo(ReserveFundsResponse.OutcomeCase.INSUFFICIENT_FUNDS);
        assertThat(response.getInsufficientFunds().getAvailable().getAmount()).isEqualTo("100.00");
    }

    @Test
    void givenAReservedTransaction_whenCompensatingThroughGrpc_thenTheReservationIsReleased() {
        String transactionId = "grpc-compensate-transaction";
        seedAccounts("GRPC-COMPENSATE-SOURCE", "1000.00", "GRPC-COMPENSATE-TARGET", "500.00");
        await(ledgerService.reserveFunds(
                reserveRequest(transactionId, "GRPC-COMPENSATE-SOURCE", "GRPC-COMPENSATE-TARGET", "50.00")));

        CompensateTransactionResponse response = await(ledgerService.compensateTransaction(
                CompensateTransactionRequest.newBuilder().setTransactionId(transactionId).build()));

        assertThat(response.getOutcomeCase()).isEqualTo(CompensateTransactionResponse.OutcomeCase.COMPENSATED);
        assertThat(response.getCompensated().getRestoredAvailable().getAmount()).isEqualTo("1000.00");
    }

    @Test
    void givenAMalformedRequest_whenCallingGrpc_thenInvalidArgumentIsReturned() {
        ReserveFundsRequest malformed = ReserveFundsRequest.newBuilder()
                .setTransactionId("grpc-invalid")
                .setSourceAccountId("ACC-100")
                .setTargetAccountId("ACC-200")
                .setAmount(Money.newBuilder().setAmount("not-money").setCurrency("USD").build())
                .build();

        assertThatThrownBy(() -> await(ledgerService.reserveFunds(malformed)))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(error -> ((StatusRuntimeException) error).getStatus().getCode())
                .isEqualTo(io.grpc.Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void givenAZeroAmount_whenReservingThroughGrpc_thenInvalidArgumentIsReturned() {
        ReserveFundsRequest zeroAmount = reserveRequest("grpc-zero", "ACC-100", "ACC-200", "0.00");

        assertThatThrownBy(() -> await(ledgerService.reserveFunds(zeroAmount)))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(error -> ((StatusRuntimeException) error).getStatus().getCode())
                .isEqualTo(io.grpc.Status.Code.INVALID_ARGUMENT);
    }

    private static ReserveFundsRequest reserveRequest(String transactionId, String sourceId, String targetId, String amount) {
        return ReserveFundsRequest.newBuilder()
                .setTransactionId(transactionId)
                .setSourceAccountId(sourceId)
                .setTargetAccountId(targetId)
                .setAmount(Money.newBuilder().setAmount(amount).setCurrency("USD").build())
                .build();
    }

    private static <T> T await(io.smallrye.mutiny.Uni<T> response) {
        return response.await().atMost(TIMEOUT);
    }

    private void seedAccounts(String sourceId, String sourceAmount, String targetId, String targetAmount) {
        await(sessionFactory.withTransaction(session -> session
                .persist(new AccountEntity(sourceId, "USD", new BigDecimal(sourceAmount)))
                .chain(ignored -> session.persist(new AccountEntity(targetId, "USD", new BigDecimal(targetAmount))))));
    }
}
