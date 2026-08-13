package org.bank.orchestrator.infrastructure.rest;

import java.math.BigDecimal;

public record CreateTransactionRequest(String sourceAccountId, String targetAccountId, BigDecimal amount, String currency) {}
