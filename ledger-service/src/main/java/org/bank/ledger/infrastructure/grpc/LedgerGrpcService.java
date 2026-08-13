package org.bank.ledger.infrastructure.grpc;

import io.quarkus.grpc.GrpcService;
import io.quarkus.grpc.RegisterInterceptor;
import io.smallrye.mutiny.Uni;
import org.bank.contracts.ledger.v1.CompensateTransactionRequest;
import org.bank.contracts.ledger.v1.CompensateTransactionResponse;
import org.bank.contracts.ledger.v1.ConfirmTransactionRequest;
import org.bank.contracts.ledger.v1.ConfirmTransactionResponse;
import org.bank.contracts.ledger.v1.MutinyLedgerServiceGrpc;
import org.bank.contracts.ledger.v1.ReserveFundsRequest;
import org.bank.contracts.ledger.v1.ReserveFundsResponse;
import org.bank.ledger.application.CompensateTransactionUseCase;
import org.bank.ledger.application.ConfirmTransactionUseCase;
import org.bank.ledger.application.ReserveFundsUseCase;
import org.bank.ledger.infrastructure.fault.DevConfirmFailureGrpcServerInterceptor;
import org.hibernate.reactive.mutiny.Mutiny;

@GrpcService
@RegisterInterceptor(DevConfirmFailureGrpcServerInterceptor.class)
public class LedgerGrpcService extends MutinyLedgerServiceGrpc.LedgerServiceImplBase {

    private final ReserveFundsUseCase reserveFundsUseCase;
    private final ConfirmTransactionUseCase confirmTransactionUseCase;
    private final CompensateTransactionUseCase compensateTransactionUseCase;
    private final Mutiny.SessionFactory sessionFactory;

    public LedgerGrpcService(
            ReserveFundsUseCase reserveFundsUseCase,
            ConfirmTransactionUseCase confirmTransactionUseCase,
            CompensateTransactionUseCase compensateTransactionUseCase,
            Mutiny.SessionFactory sessionFactory) {
        this.reserveFundsUseCase = reserveFundsUseCase;
        this.confirmTransactionUseCase = confirmTransactionUseCase;
        this.compensateTransactionUseCase = compensateTransactionUseCase;
        this.sessionFactory = sessionFactory;
    }

    @Override
    public Uni<ReserveFundsResponse> reserveFunds(ReserveFundsRequest request) {
        try {
            var command = LedgerProtoMapper.toCommand(request);
            return sessionFactory.withTransaction(session -> reserveFundsUseCase.reserveFunds(command))
                    .map(LedgerProtoMapper::toResponse);
        } catch (IllegalArgumentException exception) {
            return Uni.createFrom().failure(LedgerProtoMapper.invalidRequest(exception));
        }
    }

    @Override
    public Uni<ConfirmTransactionResponse> confirmTransaction(ConfirmTransactionRequest request) {
        try {
            var command = LedgerProtoMapper.toCommand(request);
            return sessionFactory.withTransaction(session -> confirmTransactionUseCase.confirmTransaction(command))
                    .map(LedgerProtoMapper::toResponse);
        } catch (IllegalArgumentException exception) {
            return Uni.createFrom().failure(LedgerProtoMapper.invalidRequest(exception));
        }
    }

    @Override
    public Uni<CompensateTransactionResponse> compensateTransaction(CompensateTransactionRequest request) {
        try {
            var command = LedgerProtoMapper.toCommand(request);
            return sessionFactory.withTransaction(session -> compensateTransactionUseCase.compensateTransaction(command))
                    .map(LedgerProtoMapper::toResponse);
        } catch (IllegalArgumentException exception) {
            return Uni.createFrom().failure(LedgerProtoMapper.invalidRequest(exception));
        }
    }
}
