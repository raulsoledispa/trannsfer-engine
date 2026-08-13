package org.bank.ledger.application;

import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Map;
import java.util.Set;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationRepository;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.ReserveResult;

@ApplicationScoped
public class ReserveFundsUseCase {

    private final AccountRepository accountRepository;
    private final ReservationRepository reservationRepository;

    public ReserveFundsUseCase(AccountRepository accountRepository, ReservationRepository reservationRepository) {
        this.accountRepository = accountRepository;
        this.reservationRepository = reservationRepository;
    }

    public Uni<ReserveResult> reserveFunds(ReserveFundsCommand command) {
        return accountRepository
                .findForUpdate(Set.of(command.sourceAccountId(), command.targetAccountId()))
                .flatMap(accounts -> reserve(command, accounts));
    }

    private Uni<ReserveResult> reserve(ReserveFundsCommand command, Map<AccountId, Account> accounts) {
        Account source = accounts.get(command.sourceAccountId());
        if (source == null) {
            return Uni.createFrom().item(new ReserveResult.AccountNotFound(command.sourceAccountId()));
        }
        Account target = accounts.get(command.targetAccountId());
        if (target == null) {
            return Uni.createFrom().item(new ReserveResult.AccountNotFound(command.targetAccountId()));
        }

        ReserveResult result = source.reserve(command.transactionId(), command.amount());
        return switch (result) {
            case ReserveResult.Reserved reserved -> accountRepository
                    .save(new AccountPair(reserved.account(), target))
                    .chain(ignored -> reservationRepository.save(new ReservationRecord(
                            command.transactionId(),
                            command.sourceAccountId(),
                            command.targetAccountId(),
                            reserved.reservedAmount(),
                            ReservationStatus.PENDING)))
                    .replaceWith(result);
            case ReserveResult.InsufficientFunds ignored -> Uni.createFrom().item(result);
            case ReserveResult.AccountNotFound ignored -> Uni.createFrom().item(result);
        };
    }
}
