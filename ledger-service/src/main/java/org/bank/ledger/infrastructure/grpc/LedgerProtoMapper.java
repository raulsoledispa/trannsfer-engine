package org.bank.ledger.infrastructure.grpc;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.math.BigDecimal;
import java.util.Currency;
import org.bank.contracts.ledger.v1.AccountNotFound;
import org.bank.contracts.ledger.v1.CompensateTransactionRequest;
import org.bank.contracts.ledger.v1.CompensateTransactionResponse;
import org.bank.contracts.ledger.v1.Compensated;
import org.bank.contracts.ledger.v1.ConfirmTransactionRequest;
import org.bank.contracts.ledger.v1.ConfirmTransactionResponse;
import org.bank.contracts.ledger.v1.Confirmed;
import org.bank.contracts.ledger.v1.InsufficientFunds;
import org.bank.contracts.ledger.v1.Money;
import org.bank.contracts.ledger.v1.NothingToCompensate;
import org.bank.contracts.ledger.v1.NotReserved;
import org.bank.contracts.ledger.v1.ReserveFundsRequest;
import org.bank.contracts.ledger.v1.ReserveFundsResponse;
import org.bank.contracts.ledger.v1.Reserved;
import org.bank.ledger.application.CompensateTransactionCommand;
import org.bank.ledger.application.ConfirmTransactionCommand;
import org.bank.ledger.application.ReserveFundsCommand;
import org.bank.ledger.domain.ConfirmResult;
import org.bank.ledger.domain.ReleaseResult;
import org.bank.ledger.domain.ReserveResult;

final class LedgerProtoMapper {

    private LedgerProtoMapper() {
    }

    static ReserveFundsCommand toCommand(ReserveFundsRequest request) {
        org.bank.ledger.domain.Money amount = toDomainMoney(request.getAmount());
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("amount must be greater than zero");
        }
        return new ReserveFundsCommand(
                new org.bank.ledger.domain.TransactionId(request.getTransactionId()),
                new org.bank.ledger.domain.AccountId(request.getSourceAccountId()),
                new org.bank.ledger.domain.AccountId(request.getTargetAccountId()),
                amount);
    }

    static ConfirmTransactionCommand toCommand(ConfirmTransactionRequest request) {
        return new ConfirmTransactionCommand(new org.bank.ledger.domain.TransactionId(request.getTransactionId()));
    }

    static CompensateTransactionCommand toCommand(CompensateTransactionRequest request) {
        return new CompensateTransactionCommand(new org.bank.ledger.domain.TransactionId(request.getTransactionId()));
    }

    static ReserveFundsResponse toResponse(ReserveResult result) {
        return switch (result) {
            case ReserveResult.Reserved reserved -> ReserveFundsResponse.newBuilder()
                    .setReserved(Reserved.newBuilder()
                            .setTransactionId(reserved.transactionId().value())
                            .setReservedAmount(toProtoMoney(reserved.reservedAmount()))
                            .setAvailableBalance(toProtoMoney(reserved.account().available()))
                            .build())
                    .build();
            case ReserveResult.InsufficientFunds insufficientFunds -> ReserveFundsResponse.newBuilder()
                    .setInsufficientFunds(InsufficientFunds.newBuilder()
                            .setAvailable(toProtoMoney(insufficientFunds.available()))
                            .setRequested(toProtoMoney(insufficientFunds.requested()))
                            .build())
                    .build();
            case ReserveResult.AccountNotFound accountNotFound -> ReserveFundsResponse.newBuilder()
                    .setAccountNotFound(AccountNotFound.newBuilder()
                            .setAccountId(accountNotFound.accountId().value())
                            .build())
                    .build();
        };
    }

    static ConfirmTransactionResponse toResponse(ConfirmResult result) {
        return switch (result) {
            case ConfirmResult.Confirmed confirmed -> ConfirmTransactionResponse.newBuilder()
                    .setConfirmed(Confirmed.newBuilder()
                            .setTransactionId(confirmed.transactionId().value())
                            .setSourceAvailable(toProtoMoney(confirmed.account().available()))
                            .build())
                    .build();
            case ConfirmResult.NotReserved notReserved -> ConfirmTransactionResponse.newBuilder()
                    .setNotReserved(NotReserved.newBuilder()
                            .setTransactionId(notReserved.transactionId().value())
                            .setCurrentState("NOT_RESERVED")
                            .build())
                    .build();
            case ConfirmResult.AccountNotFound accountNotFound -> ConfirmTransactionResponse.newBuilder()
                    .setAccountNotFound(AccountNotFound.newBuilder()
                            .setAccountId(accountNotFound.accountId().value())
                            .build())
                    .build();
        };
    }

    static CompensateTransactionResponse toResponse(ReleaseResult result) {
        return switch (result) {
            case ReleaseResult.Released released -> CompensateTransactionResponse.newBuilder()
                    .setCompensated(Compensated.newBuilder()
                            .setTransactionId(released.transactionId().value())
                            .setRestoredAvailable(toProtoMoney(released.account().available()))
                            .build())
                    .build();
            case ReleaseResult.NothingToRelease nothingToRelease -> CompensateTransactionResponse.newBuilder()
                    .setNothingToCompensate(NothingToCompensate.newBuilder()
                            .setTransactionId(nothingToRelease.transactionId().value())
                            .build())
                    .build();
        };
    }

    static StatusRuntimeException invalidRequest(IllegalArgumentException exception) {
        return Status.INVALID_ARGUMENT.withDescription(exception.getMessage()).withCause(exception).asRuntimeException();
    }

    private static org.bank.ledger.domain.Money toDomainMoney(Money money) {
        return new org.bank.ledger.domain.Money(
                new BigDecimal(money.getAmount()), Currency.getInstance(money.getCurrency()));
    }

    private static Money toProtoMoney(org.bank.ledger.domain.Money money) {
        return Money.newBuilder()
                .setAmount(money.amount().toPlainString())
                .setCurrency(money.currency().getCurrencyCode())
                .build();
    }
}
