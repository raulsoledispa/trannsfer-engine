package org.bank.ledger.infrastructure.persistence;

import java.util.Currency;
import java.util.List;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.Reservation;
import org.bank.ledger.domain.TransactionId;

/**
 * The anti-corruption layer between {@code AccountEntity}/{@code ReservationEntity}
 * and {@link Account}. Explicit, one direction per method — neither vocabulary
 * leaks past this class.
 */
public final class AccountMapper {

    private AccountMapper() {
    }

    /**
     * Builds the domain aggregate from its stored row plus whatever reservations
     * were still PENDING against it when read. {@code pendingReservations} must
     * already be filtered to this account's id and to PENDING status — the mapper
     * does not query, it only translates what it is given.
     */
    public static Account toDomain(AccountEntity entity, List<ReservationEntity> pendingReservations) {
        Currency currency = Currency.getInstance(entity.currency);
        Money available = new Money(entity.availableAmount, currency);
        List<Reservation> reservations = pendingReservations.stream()
                .map(reservationEntity -> toDomainReservation(reservationEntity, currency))
                .toList();
        return Account.reconstitute(new AccountId(entity.accountId), available, reservations);
    }

    private static Reservation toDomainReservation(ReservationEntity entity, Currency currency) {
        return new Reservation(new TransactionId(entity.transactionId), new Money(entity.amount, currency));
    }

    /** Writes only the balance column — reservation lifecycle is a separate row, mapped in {@link AccountRepositoryPanache}. */
    public static void applyBalance(Account account, AccountEntity entity) {
        entity.availableAmount = account.available().amount();
    }

    public static AccountEntity newEntityFor(Account account) {
        AccountEntity entity = new AccountEntity();
        entity.accountId = account.id().value();
        entity.currency = account.available().currency().getCurrencyCode();
        applyBalance(account, entity);
        return entity;
    }
}
