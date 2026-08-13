package org.bank.orchestrator.application;

import java.util.Objects;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.TraceId;

public record CreateTransferCommand(
        TransactionId transactionId, AccountId sourceAccountId, AccountId targetAccountId, Money amount, TraceId traceId) {

    public CreateTransferCommand {
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(sourceAccountId, "sourceAccountId must not be null");
        Objects.requireNonNull(targetAccountId, "targetAccountId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(traceId, "traceId must not be null");
    }
}
