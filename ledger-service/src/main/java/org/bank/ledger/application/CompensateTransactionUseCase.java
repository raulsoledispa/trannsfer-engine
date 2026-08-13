package org.bank.ledger.application;

import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.application.port.out.ReservationLookup;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationRepository;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.ReleaseResult;

@ApplicationScoped
public class CompensateTransactionUseCase {

    private final AccountRepository accountRepository;
    private final ReservationRepository reservationRepository;

    public CompensateTransactionUseCase(AccountRepository accountRepository, ReservationRepository reservationRepository) {
        this.accountRepository = accountRepository;
        this.reservationRepository = reservationRepository;
    }

    public Uni<ReleaseResult> compensateTransaction(CompensateTransactionCommand command) {
        return reservationRepository
                .findByTransactionForUpdate(command.transactionId())
                .flatMap(reservation -> loadAccounts(reservation).flatMap(accounts -> compensate(command, reservation, accounts)));
    }

    private Uni<Optional<AccountPair>> loadAccounts(Optional<ReservationLookup> lookup) {
        if (lookup.isEmpty()) {
            return Uni.createFrom().item(Optional.empty());
        }
        ReservationRecord reservation = lookup.orElseThrow().reservation();
        return accountRepository.findForUpdate(Set.of(reservation.sourceAccountId(), reservation.targetAccountId()))
                .map(accounts -> accountPair(reservation, accounts));
    }

    private Uni<ReleaseResult> compensate(
            CompensateTransactionCommand command, Optional<ReservationLookup> lookup, Optional<AccountPair> accounts) {
        if (lookup.isEmpty()) {
            return Uni.createFrom().item(new ReleaseResult.NothingToRelease(command.transactionId()));
        }

        // An already-CONFIRMED or already-COMPENSATED reservation isn't included in
        // the reconstituted source account's pending map (see AccountRepositoryPanache),
        // so release() naturally and correctly falls through to NothingToRelease for
        // both — unlike confirm's idempotency gap, retrying compensate after it already
        // succeeded is harmless: the orchestrator reads NothingToRelease as "nothing
        // left to do," which is the right terminal signal, not a false negative.
        if (accounts.isEmpty()) {
            return Uni.createFrom().item(new ReleaseResult.NothingToRelease(command.transactionId()));
        }
        AccountPair accountPair = accounts.orElseThrow();
        ReleaseResult result = accountPair.source().release(command.transactionId());
        return switch (result) {
            case ReleaseResult.Released released -> accountRepository
                    .save(new AccountPair(released.account(), accountPair.target()))
                    .chain(ignored -> reservationRepository.save(new ReservationRecord(
                            command.transactionId(),
                            accountPair.source().id(),
                            accountPair.target().id(),
                            released.releasedAmount(),
                            ReservationStatus.COMPENSATED)))
                    .replaceWith(result);
            case ReleaseResult.NothingToRelease ignored -> Uni.createFrom().item(result);
        };
    }

    private static Optional<AccountPair> accountPair(ReservationRecord reservation, Map<org.bank.ledger.domain.AccountId, org.bank.ledger.domain.Account> accounts) {
        org.bank.ledger.domain.Account source = accounts.get(reservation.sourceAccountId());
        org.bank.ledger.domain.Account target = accounts.get(reservation.targetAccountId());
        return source == null || target == null ? Optional.empty() : Optional.of(new AccountPair(source, target));
    }
}
