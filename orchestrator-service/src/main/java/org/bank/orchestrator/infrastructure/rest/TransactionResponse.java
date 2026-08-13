package org.bank.orchestrator.infrastructure.rest;

import java.math.BigDecimal;

public record TransactionResponse(
        String transactionId,
        String sourceAccountId,
        String targetAccountId,
        BigDecimal amount,
        String currency,
        String status) {}
