package org.bank.orchestrator.application;

public class LedgerTransportFailure extends RuntimeException {

    public LedgerTransportFailure(String message) {
        super(message);
    }

    public LedgerTransportFailure(String message, Throwable cause) {
        super(message, cause);
    }
}
