package org.bank.orchestrator.application;

import java.util.Objects;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;

public record CreateTransferCommand(AccountId sourceAccountId, AccountId targetAccountId, Money amount) {

    public CreateTransferCommand {
        Objects.requireNonNull(sourceAccountId, "sourceAccountId must not be null");
        Objects.requireNonNull(targetAccountId, "targetAccountId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
    }
}
