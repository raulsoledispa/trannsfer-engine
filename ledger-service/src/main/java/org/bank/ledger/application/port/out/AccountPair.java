package org.bank.ledger.application.port.out;

import org.bank.ledger.domain.Account;

public record AccountPair(Account source, Account target) {
}
