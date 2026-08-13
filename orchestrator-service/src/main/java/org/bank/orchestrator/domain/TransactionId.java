package org.bank.orchestrator.domain;

import java.util.Objects;

public record TransactionId(String value) {

    public TransactionId {
        Objects.requireNonNull(value, "value must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("value must not be blank");
        }
    }
}
