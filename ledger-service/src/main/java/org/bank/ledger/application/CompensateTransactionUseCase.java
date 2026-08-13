package org.bank.ledger.application;

import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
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
                .map(accounts -> AccountPair.from(reservation, accounts));
    }

    private Uni<ReleaseResult> compensate(
            CompensateTransactionCommand command, Optional<ReservationLookup> lookup, Optional<AccountPair> accounts) {
        if (lookup.isEmpty()) {
            return Uni.createFrom().item(new ReleaseResult.NothingToRelease(command.transactionId()));
        }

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
}
