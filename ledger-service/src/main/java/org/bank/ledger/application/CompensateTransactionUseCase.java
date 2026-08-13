package org.bank.ledger.application;

import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.application.port.out.ReservationLookup;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.ReleaseResult;

@ApplicationScoped
public class CompensateTransactionUseCase {

    private final AccountRepository accountRepository;

    public CompensateTransactionUseCase(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    public Uni<ReleaseResult> compensateTransaction(CompensateTransactionCommand command) {
        return accountRepository
                .findPairByTransactionForUpdate(command.transactionId())
                .flatMap(pair -> compensate(command, pair));
    }

    private Uni<ReleaseResult> compensate(CompensateTransactionCommand command, Optional<ReservationLookup> lookup) {
        if (lookup.isEmpty()) {
            return Uni.createFrom().item(new ReleaseResult.NothingToRelease(command.transactionId()));
        }

        // An already-CONFIRMED or already-COMPENSATED reservation isn't included in
        // the reconstituted source account's pending map (see AccountRepositoryPanache),
        // so release() naturally and correctly falls through to NothingToRelease for
        // both — unlike confirm's idempotency gap, retrying compensate after it already
        // succeeded is harmless: the orchestrator reads NothingToRelease as "nothing
        // left to do," which is the right terminal signal, not a false negative.
        AccountPair accounts = lookup.get().accounts();
        ReleaseResult result = accounts.source().release(command.transactionId());
        return switch (result) {
            case ReleaseResult.Released released -> accountRepository
                    .save(
                            new AccountPair(released.account(), accounts.target()),
                            new ReservationRecord(
                                    command.transactionId(),
                                    accounts.source().id(),
                                    accounts.target().id(),
                                    released.releasedAmount(),
                                    ReservationStatus.COMPENSATED))
                    .replaceWith(result);
            case ReleaseResult.NothingToRelease ignored -> Uni.createFrom().item(result);
        };
    }
}
