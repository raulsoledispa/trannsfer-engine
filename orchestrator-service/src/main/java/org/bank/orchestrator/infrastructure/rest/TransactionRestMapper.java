package org.bank.orchestrator.infrastructure.rest;

import java.util.Currency;
import org.bank.orchestrator.application.CreateTransferCommand;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.Transfer;

final class TransactionRestMapper {

    private TransactionRestMapper() {
    }

    static CreateTransferCommand toCommand(CreateTransactionRequest request, String idempotencyKey, String traceId) {
        if (request == null) {
            throw new IllegalArgumentException("request must not be null");
        }
        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || request.sourceAccountId() == null
                || request.targetAccountId() == null
                || request.amount() == null
                || request.currency() == null) {
            throw new IllegalArgumentException("Idempotency-Key, sourceAccountId, targetAccountId, amount and currency are required");
        }
        Money amount = new Money(request.amount(), Currency.getInstance(request.currency()));
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("amount must be greater than zero");
        }
        return new CreateTransferCommand(
                new org.bank.orchestrator.domain.TransactionId(idempotencyKey),
                new AccountId(request.sourceAccountId()),
                new AccountId(request.targetAccountId()),
                amount,
                new org.bank.orchestrator.domain.TraceId(traceId));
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
