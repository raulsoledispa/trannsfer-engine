package org.bank.ledger.application;

import org.bank.ledger.domain.TransactionId;

public record CompensateTransactionCommand(TransactionId transactionId) {
}
