package org.bank.orchestrator.domain;

public enum TransferStatus {
    PENDING,
    RESERVED,
    COMPLETED,
    REJECTED,
    CANCELLED_COMPENSATED,
    COMPENSATION_FAILED
}
