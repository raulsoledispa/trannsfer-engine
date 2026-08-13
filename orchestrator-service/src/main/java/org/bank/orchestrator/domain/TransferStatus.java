package org.bank.orchestrator.domain;

public enum TransferStatus {
    PENDING,
    LEDGER_UNAVAILABLE,
    RESERVED,
    COMPLETED,
    REJECTED,
    CANCELLED_COMPENSATED,
    COMPENSATION_FAILED
}
