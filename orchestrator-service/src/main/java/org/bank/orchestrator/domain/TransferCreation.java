package org.bank.orchestrator.domain;

public sealed interface TransferCreation {

    record Created() implements TransferCreation {}

    record AlreadyExists(Transfer transfer) implements TransferCreation {}
}
