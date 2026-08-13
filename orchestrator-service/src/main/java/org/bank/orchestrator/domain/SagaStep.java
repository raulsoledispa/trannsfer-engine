package org.bank.orchestrator.domain;

public enum SagaStep {
    INITIATION,
    RESERVE,
    CONFIRM,
    COMPENSATE
}
