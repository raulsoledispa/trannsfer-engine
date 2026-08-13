package org.bank.orchestrator.application;

public final class LedgerTransportFailure extends RuntimeException {

    public LedgerTransportFailure(String message) {
        super(message);
    }

    public LedgerTransportFailure(String message, Throwable cause) {
        super(message, cause);
    }
}
