package org.bank.orchestrator.application;

import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;

public sealed interface GetTransferResult {

    record Found(Transfer transfer) implements GetTransferResult {}

    record NotFound(TransactionId transactionId) implements GetTransferResult {}
}
