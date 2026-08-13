package org.bank.ledger.application;

import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.application.port.out.ReservationLookup;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.ConfirmResult;

@ApplicationScoped
public class ConfirmTransactionUseCase {

    private final AccountRepository accountRepository;

    public ConfirmTransactionUseCase(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    public Uni<ConfirmResult> confirmTransaction(ConfirmTransactionCommand command) {
        return accountRepository
                .findPairByTransactionForUpdate(command.transactionId())
                .flatMap(pair -> confirm(command, pair));
    }

    private Uni<ConfirmResult> confirm(ConfirmTransactionCommand command, Optional<ReservationLookup> lookup) {
        if (lookup.isEmpty()) {
            return Uni.createFrom().item(new ConfirmResult.NotReserved(command.transactionId()));
        }

        ReservationLookup found = lookup.get();
        if (found.reservation().status() == ReservationStatus.CONFIRMED) {
            // Idempotent replay (ADR-005: the orchestrator retries on unknown answers).
            // Answering NotReserved here would look like "never reserved" to a caller
            // and risk compensating a transfer that already completed.
            return Uni.createFrom().item(new ConfirmResult.Confirmed(
                    found.accounts().source(), command.transactionId(), found.reservation().amount()));
        }

        AccountPair accounts = found.accounts();
        ConfirmResult result = accounts.source().confirm(command.transactionId());
        return switch (result) {
            case ConfirmResult.Confirmed confirmed -> accountRepository
                    .save(
                            new AccountPair(confirmed.account(), accounts.target().credit(confirmed.confirmedAmount())),
                            new ReservationRecord(
                                    command.transactionId(),
                                    accounts.source().id(),
                                    accounts.target().id(),
                                    confirmed.confirmedAmount(),
                                    ReservationStatus.CONFIRMED))
                    .replaceWith(result);
            case ConfirmResult.NotReserved ignored -> Uni.createFrom().item(result);
            case ConfirmResult.AccountNotFound ignored -> Uni.createFrom().item(result);
        };
    }
}
