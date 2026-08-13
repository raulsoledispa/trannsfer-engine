package org.bank.orchestrator.infrastructure.grpc;

import io.grpc.StatusRuntimeException;
import io.quarkus.grpc.GrpcClient;
import io.quarkus.grpc.RegisterClientInterceptor;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.faulttolerance.Bulkhead;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.faulttolerance.exceptions.TimeoutException;
import org.bank.contracts.ledger.v1.LedgerService;
import org.bank.orchestrator.application.LedgerTransportFailure;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.CompensateOutcome;
import org.bank.orchestrator.domain.ConfirmOutcome;
import org.bank.orchestrator.domain.LedgerPort;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.ReserveOutcome;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.infrastructure.trace.TraceIdGrpcClientInterceptor;
import org.jboss.logging.Logger;

/**
 * A timeout is retried like any other transient transport failure (ADR-005). It is the one
 * failure whose outcome is genuinely unknown — the call may have reached the ledger and
 * committed — so giving up would strand a reservation with no way to reconcile it.
 *
 * <p>Retrying is safe because every ledger operation is idempotent on the transaction id: a
 * repeated reserve returns the existing reservation without debiting again, a repeated confirm
 * short-circuits on an already-confirmed reservation, and a repeated compensation finds nothing
 * pending to release. The retry therefore re-asks rather than re-executes, and resolves the
 * ambiguity instead of leaving it behind.
 *
 * <p>{@code retryOn} and {@code failOn} name the same failures on purpose: ADR-005 has one
 * definition of a transient transport fault, and a fault worth retrying is also evidence the
 * ledger is unwell. Note the circuit breaker sits inside the retry, so it scores every attempt
 * rather than the final outcome — a call that succeeds on its second attempt still records the
 * first as a failure.
 */
@ApplicationScoped
public class GrpcLedgerAdapter implements LedgerPort {

    private static final Logger LOG = Logger.getLogger(GrpcLedgerAdapter.class);

    private final LedgerService ledgerService;

    public GrpcLedgerAdapter(
            @GrpcClient("ledger-service")
                    @RegisterClientInterceptor(TraceIdGrpcClientInterceptor.class)
                    LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @Override
    @Timeout
    @Retry(retryOn = {RetryableLedgerFailure.class, TimeoutException.class})
    @CircuitBreaker(failOn = {RetryableLedgerFailure.class, TimeoutException.class})
    @Bulkhead
    @Fallback(fallbackMethod = "reserveFallback")
    public ReserveOutcome reserveFunds(
            TransactionId transactionId, AccountId sourceAccountId, AccountId targetAccountId, Money amount) {
        try {
            return LedgerProtoMapper.toReserveOutcome(ledgerService
                    .reserveFunds(LedgerProtoMapper.reserveRequest(transactionId, sourceAccountId, targetAccountId, amount))
                    .await()
                    .indefinitely());
        } catch (StatusRuntimeException exception) {
            throw transportFailure("reserve", exception);
        }
    }

    @Override
    @Timeout
    @Retry(retryOn = {RetryableLedgerFailure.class, TimeoutException.class})
    @CircuitBreaker(failOn = {RetryableLedgerFailure.class, TimeoutException.class})
    @Bulkhead
    @Fallback(fallbackMethod = "confirmFallback")
    public ConfirmOutcome confirmTransaction(TransactionId transactionId) {
        try {
            return LedgerProtoMapper.toConfirmOutcome(ledgerService
                    .confirmTransaction(LedgerProtoMapper.confirmRequest(transactionId))
                    .await()
                    .indefinitely());
        } catch (StatusRuntimeException exception) {
            throw transportFailure("confirm", exception);
        }
    }

    @Override
    @Timeout
    @Retry(retryOn = {RetryableLedgerFailure.class, TimeoutException.class})
    @CircuitBreaker(failOn = {RetryableLedgerFailure.class, TimeoutException.class})
    @Bulkhead
    @Fallback(fallbackMethod = "compensateFallback")
    public CompensateOutcome compensateTransaction(TransactionId transactionId) {
        try {
            return LedgerProtoMapper.toCompensateOutcome(ledgerService
                    .compensateTransaction(LedgerProtoMapper.compensateRequest(transactionId))
                    .await()
                    .indefinitely());
        } catch (StatusRuntimeException exception) {
            throw transportFailure("compensate", exception);
        }
    }

    private static LedgerTransportFailure transportFailure(String operation, StatusRuntimeException exception) {
        LOG.warnf(
                "Ledger %s request failed with gRPC status %s: %s",
                operation,
                exception.getStatus().getCode(),
                exception.getStatus().getDescription());
        if (exception.getStatus().getCode() == io.grpc.Status.Code.UNAVAILABLE
                || exception.getStatus().getCode() == io.grpc.Status.Code.DEADLINE_EXCEEDED) {
            return new RetryableLedgerFailure(operation, exception);
        }
        return new LedgerTransportFailure("ledger " + operation + " request failed", exception);
    }

    ReserveOutcome reserveFallback(
            TransactionId transactionId, AccountId sourceAccountId, AccountId targetAccountId, Money amount) {
        throw resilienceFailure("reserve");
    }

    ConfirmOutcome confirmFallback(TransactionId transactionId) {
        throw resilienceFailure("confirm");
    }

    CompensateOutcome compensateFallback(TransactionId transactionId) {
        throw resilienceFailure("compensate");
    }

    private static LedgerTransportFailure resilienceFailure(String operation) {
        return new LedgerTransportFailure("ledger " + operation + " request failed after resilience policy");
    }

    private static final class RetryableLedgerFailure extends LedgerTransportFailure {

        private RetryableLedgerFailure(String operation, StatusRuntimeException cause) {
            super("ledger " + operation + " request failed", cause);
        }
    }
}
