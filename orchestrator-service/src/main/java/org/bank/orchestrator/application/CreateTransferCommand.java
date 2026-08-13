package org.bank.orchestrator.application;

import java.util.Objects;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;

public record CreateTransferCommand(
        TransactionId transactionId, AccountId sourceAccountId, AccountId targetAccountId, Money amount) {

    public CreateTransferCommand {
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(sourceAccountId, "sourceAccountId must not be null");
        Objects.requireNonNull(targetAccountId, "targetAccountId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
    }
}
