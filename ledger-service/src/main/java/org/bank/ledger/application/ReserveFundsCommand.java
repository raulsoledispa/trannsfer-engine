package org.bank.ledger.application;

import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.TransactionId;

public record ReserveFundsCommand(
        TransactionId transactionId, AccountId sourceAccountId, AccountId targetAccountId, Money amount) {
}
