package org.bank.ledger.application.port.out;

import io.smallrye.mutiny.Uni;
import java.util.Map;
import java.util.Set;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;

public interface AccountRepository {

    /**
     * Locks the accounts in ascending {@link AccountId} order (ADR-004) and returns
     * whichever of them exist, keyed by id. A missing id is simply absent from the map —
     * the caller decides what that means for the operation in progress.
     */
    Uni<Map<AccountId, Account>> findForUpdate(Set<AccountId> ids);

    Uni<Void> save(AccountPair pair);
}
