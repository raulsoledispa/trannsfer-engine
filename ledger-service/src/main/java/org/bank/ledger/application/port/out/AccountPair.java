package org.bank.ledger.application.port.out;

import java.util.Map;
import java.util.Optional;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;

public record AccountPair(Account source, Account target) {

    public static Optional<AccountPair> from(ReservationRecord reservation, Map<AccountId, Account> accounts) {
        Account source = accounts.get(reservation.sourceAccountId());
        Account target = accounts.get(reservation.targetAccountId());
        return source == null || target == null ? Optional.empty() : Optional.of(new AccountPair(source, target));
    }
}
