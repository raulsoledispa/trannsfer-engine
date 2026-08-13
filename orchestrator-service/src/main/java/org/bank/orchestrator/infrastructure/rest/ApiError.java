package org.bank.orchestrator.infrastructure.rest;

public record ApiError(String code, String message, String transactionId, String traceId) {

    public ApiError(String message) {
        this("INVALID_REQUEST", message, null, null);
    }
}
