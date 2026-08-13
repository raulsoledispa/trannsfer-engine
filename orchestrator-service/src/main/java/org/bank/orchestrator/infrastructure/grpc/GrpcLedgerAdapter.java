package org.bank.orchestrator.infrastructure.grpc;

import io.grpc.StatusRuntimeException;
import io.quarkus.grpc.GrpcClient;
import io.quarkus.grpc.RegisterClientInterceptor;
import jakarta.enterprise.context.ApplicationScoped;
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

@ApplicationScoped
public class GrpcLedgerAdapter implements LedgerPort {

    private static final Logger LOG = Logger.getLogger(GrpcLedgerAdapter.class);

    private final LedgerService ledgerService;

    public GrpcLedgerAdapter(
            @GrpcClient("ledger-service") @RegisterClientInterceptor(TraceIdGrpcClientInterceptor.class) LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @Override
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
        return new LedgerTransportFailure("ledger " + operation + " request failed", exception);
    }
}
