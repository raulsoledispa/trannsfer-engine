package org.bank.ledger.infrastructure.persistence;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.util.Currency;
import java.util.Optional;
import org.bank.ledger.application.port.out.ReservationLookup;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationRepository;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.TransactionId;

@ApplicationScoped
public class ReservationRepositoryPanache implements ReservationRepository {

    @Override
    public Uni<Optional<ReservationLookup>> findByTransactionForUpdate(TransactionId transactionId) {
        return Panache.getSession()
                .chain(session -> session
                        .find(ReservationEntity.class, transactionId.value(), LockModeType.PESSIMISTIC_WRITE)
                        .chain(reservation -> reservation == null
                                ? Uni.createFrom().item(Optional.<ReservationLookup>empty())
                                : session
                                        .createNativeQuery(
                                                "select currency from account where account_id = :id", String.class)
                                        .setParameter("id", reservation.sourceAccountId)
                                        .getSingleResult()
                                        .map(currency -> Optional.of(new ReservationLookup(toRecord(reservation, currency))))));
    }

    @Override
    public Uni<Void> save(ReservationRecord reservation) {
        return Panache.getSession()
                .chain(session -> session.find(ReservationEntity.class, reservation.transactionId().value())
                        .chain(existing -> {
                            if (existing != null) {
                                existing.status = ReservationEntity.Status.valueOf(reservation.status().name());
                                return session.persist(existing);
                            }
                            return session.persist(new ReservationEntity(
                                    reservation.transactionId().value(),
                                    reservation.sourceAccountId().value(),
                                    reservation.targetAccountId().value(),
                                    reservation.amount().amount(),
                                    ReservationEntity.Status.valueOf(reservation.status().name())));
                        }))
                .replaceWithVoid();
    }

    private static ReservationRecord toRecord(ReservationEntity entity, String currency) {
        return new ReservationRecord(
                new TransactionId(entity.transactionId),
                new AccountId(entity.sourceAccountId),
                new AccountId(entity.targetAccountId),
                new Money(entity.amount, Currency.getInstance(currency)),
                ReservationStatus.valueOf(entity.status.name()));
    }
}
