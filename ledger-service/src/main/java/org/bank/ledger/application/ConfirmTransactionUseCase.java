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
import org.bank.ledger.domain.ConfirmResult;

@ApplicationScoped
public class ConfirmTransactionUseCase {

    private final AccountRepository accountRepository;
    private final ReservationRepository reservationRepository;

    public ConfirmTransactionUseCase(AccountRepository accountRepository, ReservationRepository reservationRepository) {
        this.accountRepository = accountRepository;
        this.reservationRepository = reservationRepository;
    }

    public Uni<ConfirmResult> confirmTransaction(ConfirmTransactionCommand command) {
        return reservationRepository
                .findByTransactionForUpdate(command.transactionId())
                .flatMap(reservation -> loadAccounts(reservation).flatMap(accounts -> confirm(command, reservation, accounts)));
    }

    private Uni<Optional<AccountPair>> loadAccounts(Optional<ReservationLookup> lookup) {
        if (lookup.isEmpty()) {
            return Uni.createFrom().item(Optional.empty());
        }
        ReservationRecord reservation = lookup.orElseThrow().reservation();
        return accountRepository.findForUpdate(Set.of(reservation.sourceAccountId(), reservation.targetAccountId()))
                .map(accounts -> accountPair(reservation, accounts));
    }

    private Uni<ConfirmResult> confirm(
            ConfirmTransactionCommand command, Optional<ReservationLookup> lookup, Optional<AccountPair> accounts) {
        if (lookup.isEmpty()) {
            return Uni.createFrom().item(new ConfirmResult.NotReserved(command.transactionId()));
        }

        ReservationLookup found = lookup.orElseThrow();
        if (accounts.isEmpty()) {
            return Uni.createFrom().item(new ConfirmResult.AccountNotFound(found.reservation().sourceAccountId()));
        }
        if (found.reservation().status() == ReservationStatus.CONFIRMED) {
            // Idempotent replay (ADR-005: the orchestrator retries on unknown answers).
            // Answering NotReserved here would look like "never reserved" to a caller
            // and risk compensating a transfer that already completed.
            return Uni.createFrom().item(new ConfirmResult.Confirmed(
                    accounts.orElseThrow().source(), command.transactionId(), found.reservation().amount()));
        }

        AccountPair accountPair = accounts.orElseThrow();
        ConfirmResult result = accountPair.source().confirm(command.transactionId());
        return switch (result) {
            case ConfirmResult.Confirmed confirmed -> accountRepository
                    .save(new AccountPair(confirmed.account(), accountPair.target().credit(confirmed.confirmedAmount())))
                    .chain(ignored -> reservationRepository.save(new ReservationRecord(
                            command.transactionId(),
                            accountPair.source().id(),
                            accountPair.target().id(),
                            confirmed.confirmedAmount(),
                            ReservationStatus.CONFIRMED)))
                    .replaceWith(result);
            case ConfirmResult.NotReserved ignored -> Uni.createFrom().item(result);
            case ConfirmResult.AccountNotFound ignored -> Uni.createFrom().item(result);
        };
    }

    private static Optional<AccountPair> accountPair(ReservationRecord reservation, Map<org.bank.ledger.domain.AccountId, org.bank.ledger.domain.Account> accounts) {
        org.bank.ledger.domain.Account source = accounts.get(reservation.sourceAccountId());
        org.bank.ledger.domain.Account target = accounts.get(reservation.targetAccountId());
        return source == null || target == null ? Optional.empty() : Optional.of(new AccountPair(source, target));
    }
}
