package org.bank.orchestrator.application;

import org.bank.orchestrator.domain.Transfer;

public sealed interface CreateTransferResult {

    record Existing(Transfer transfer) implements CreateTransferResult {}

    record LedgerUnavailable(Transfer transfer) implements CreateTransferResult {}

    record Completed(Transfer transfer) implements CreateTransferResult {}

    record Rejected(Transfer transfer) implements CreateTransferResult {}

    record CancelledCompensated(Transfer transfer) implements CreateTransferResult {}

    record CompensationFailed(Transfer transfer) implements CreateTransferResult {}
}
