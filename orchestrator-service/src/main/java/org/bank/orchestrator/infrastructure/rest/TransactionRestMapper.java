package org.bank.orchestrator.infrastructure.rest;

import java.util.Currency;
import org.bank.orchestrator.application.CreateTransferCommand;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.Transfer;

final class TransactionRestMapper {

    private TransactionRestMapper() {
    }

    static CreateTransferCommand toCommand(CreateTransactionRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request must not be null");
        }
        if (request.sourceAccountId() == null
                || request.targetAccountId() == null
                || request.amount() == null
                || request.currency() == null) {
            throw new IllegalArgumentException("sourceAccountId, targetAccountId, amount and currency are required");
        }
        return new CreateTransferCommand(
                new AccountId(request.sourceAccountId()),
                new AccountId(request.targetAccountId()),
                new Money(request.amount(), Currency.getInstance(request.currency())));
    }

    static TransactionResponse toResponse(Transfer transfer) {
        return new TransactionResponse(
                transfer.transactionId().value(),
                transfer.sourceAccountId().value(),
                transfer.targetAccountId().value(),
                transfer.amount().amount(),
                transfer.amount().currency().getCurrencyCode(),
                transfer.status().name());
    }
}
