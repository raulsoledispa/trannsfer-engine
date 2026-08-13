package org.bank.ledger.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.vertx.VertxContextSupport;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.Optional;
import java.util.function.Supplier;
import org.bank.ledger.application.port.out.ReservationLookup;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationRepository;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.TransactionId;
import org.hibernate.reactive.mutiny.Mutiny;
import org.junit.jupiter.api.Test;

@QuarkusTest
class ReservationRepositoryPanacheTest {

    @Inject
    ReservationRepository reservationRepository;

    @Inject
    Mutiny.SessionFactory sessionFactory;

    @Test
    void givenANewPendingReservation_whenSavingAndLoading_thenItsBusinessFactsRoundTrip() {
        ReservationRecord pending = reservation("reservation-roundtrip", ReservationStatus.PENDING);
        seedAccounts(pending);

        Optional<ReservationLookup> loaded = runOnVertxContext(() -> Panache.withTransaction(
                () -> reservationRepository.save(pending)
                        .chain(ignored -> reservationRepository.findByTransactionForUpdate(pending.transactionId()))));

        assertThat(loaded).contains(new ReservationLookup(pending));
    }

    @Test
    void givenAPersistedReservation_whenChangingItsStatus_thenTheNewLifecycleStateIsReturned() {
        ReservationRecord pending = reservation("reservation-status", ReservationStatus.PENDING);
        ReservationRecord confirmed = reservation("reservation-status", ReservationStatus.CONFIRMED);
        seedAccounts(pending);

        Optional<ReservationLookup> loaded = runOnVertxContext(() -> Panache.withTransaction(
                () -> reservationRepository.save(pending)
                        .chain(ignored -> reservationRepository.save(confirmed))
                        .chain(ignored -> reservationRepository.findByTransactionForUpdate(confirmed.transactionId()))));

        assertThat(loaded).contains(new ReservationLookup(confirmed));
    }

    @Test
    void givenAnUnknownTransaction_whenLoadingReservation_thenEmptyIsReturned() {
        Optional<ReservationLookup> loaded = runOnVertxContext(() -> Panache.withTransaction(
                () -> reservationRepository.findByTransactionForUpdate(new TransactionId("reservation-missing"))));

        assertThat(loaded).isEmpty();
    }

    private void seedAccounts(ReservationRecord reservation) {
        sessionFactory.withTransaction(session -> session
                        .persist(new AccountEntity(reservation.sourceAccountId().value(), "USD", new BigDecimal("1000.00")))
                        .chain(ignored -> session.persist(new AccountEntity(
                                reservation.targetAccountId().value(), "USD", new BigDecimal("500.00")))))
                .await().indefinitely();
    }

    private static ReservationRecord reservation(String transactionId, ReservationStatus status) {
        return new ReservationRecord(
                new TransactionId(transactionId),
                new AccountId("SOURCE-" + transactionId),
                new AccountId("TARGET-" + transactionId),
                new Money(new BigDecimal("100.00"), Currency.getInstance("USD")),
                status);
    }

    private static <T> T runOnVertxContext(Supplier<Uni<T>> operation) {
        try {
            return VertxContextSupport.subscribeAndAwait(operation);
        } catch (Throwable failure) {
            if (failure instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new RuntimeException(failure);
        }
    }
}
