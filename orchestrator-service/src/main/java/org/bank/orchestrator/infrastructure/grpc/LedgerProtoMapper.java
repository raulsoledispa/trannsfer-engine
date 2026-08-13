package org.bank.orchestrator.infrastructure.grpc;

import java.math.BigDecimal;
import java.util.Currency;
import org.bank.contracts.ledger.v1.CompensateTransactionRequest;
import org.bank.contracts.ledger.v1.CompensateTransactionResponse;
import org.bank.contracts.ledger.v1.ConfirmTransactionRequest;
import org.bank.contracts.ledger.v1.ConfirmTransactionResponse;
import org.bank.contracts.ledger.v1.ReserveFundsRequest;
import org.bank.contracts.ledger.v1.ReserveFundsResponse;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.CompensateOutcome;
import org.bank.orchestrator.domain.ConfirmOutcome;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.ReserveOutcome;
import org.bank.orchestrator.domain.TransactionId;

final class LedgerProtoMapper {

    private LedgerProtoMapper() {
    }

    static ReserveFundsRequest reserveRequest(
            TransactionId transactionId, AccountId sourceAccountId, AccountId targetAccountId, Money amount) {
        return ReserveFundsRequest.newBuilder()
                .setTransactionId(transactionId.value())
                .setSourceAccountId(sourceAccountId.value())
                .setTargetAccountId(targetAccountId.value())
                .setAmount(toProtoMoney(amount))
                .build();
    }

    static ConfirmTransactionRequest confirmRequest(TransactionId transactionId) {
        return ConfirmTransactionRequest.newBuilder().setTransactionId(transactionId.value()).build();
    }

    static CompensateTransactionRequest compensateRequest(TransactionId transactionId) {
        return CompensateTransactionRequest.newBuilder().setTransactionId(transactionId.value()).build();
    }

    static ReserveOutcome toReserveOutcome(ReserveFundsResponse response) {
        return switch (response.getOutcomeCase()) {
            case RESERVED -> new ReserveOutcome.Reserved(
                    new TransactionId(response.getReserved().getTransactionId()),
                    toDomainMoney(response.getReserved().getReservedAmount()));
            case INSUFFICIENT_FUNDS -> new ReserveOutcome.InsufficientFunds(
                    toDomainMoney(response.getInsufficientFunds().getAvailable()),
                    toDomainMoney(response.getInsufficientFunds().getRequested()));
            case ACCOUNT_NOT_FOUND -> new ReserveOutcome.AccountNotFound(
                    new AccountId(response.getAccountNotFound().getAccountId()));
            case OUTCOME_NOT_SET -> throw new IllegalStateException("ledger reserve response has no outcome");
        };
    }

    static ConfirmOutcome toConfirmOutcome(ConfirmTransactionResponse response) {
        return switch (response.getOutcomeCase()) {
            case CONFIRMED -> new ConfirmOutcome.Confirmed(new TransactionId(response.getConfirmed().getTransactionId()));
            case NOT_RESERVED -> new ConfirmOutcome.NotReserved(new TransactionId(response.getNotReserved().getTransactionId()));
            case ACCOUNT_NOT_FOUND -> new ConfirmOutcome.AccountNotFound(
                    new AccountId(response.getAccountNotFound().getAccountId()));
            case OUTCOME_NOT_SET -> throw new IllegalStateException("ledger confirm response has no outcome");
        };
    }

    static CompensateOutcome toCompensateOutcome(CompensateTransactionResponse response) {
        return switch (response.getOutcomeCase()) {
            case COMPENSATED -> new CompensateOutcome.Compensated(
                    new TransactionId(response.getCompensated().getTransactionId()));
            case NOTHING_TO_COMPENSATE -> new CompensateOutcome.NothingToCompensate(
                    new TransactionId(response.getNothingToCompensate().getTransactionId()));
            case OUTCOME_NOT_SET -> throw new IllegalStateException("ledger compensate response has no outcome");
        };
    }

    private static org.bank.contracts.ledger.v1.Money toProtoMoney(Money money) {
        return org.bank.contracts.ledger.v1.Money.newBuilder()
                .setAmount(money.amount().toPlainString())
                .setCurrency(money.currency().getCurrencyCode())
                .build();
    }

    private static Money toDomainMoney(org.bank.contracts.ledger.v1.Money money) {
        return new Money(new BigDecimal(money.getAmount()), Currency.getInstance(money.getCurrency()));
    }
}
