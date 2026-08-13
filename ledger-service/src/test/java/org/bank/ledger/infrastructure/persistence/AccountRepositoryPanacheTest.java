package org.bank.ledger.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.vertx.VertxContextSupport;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationRepository;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.Money;
import org.bank.ledger.domain.ReserveResult;
import org.bank.ledger.domain.TransactionId;
import org.hibernate.reactive.mutiny.Mutiny;
import org.junit.jupiter.api.Test;

/**
 * The repository under test uses {@code Panache.getSession()}, which requires an
 * active, Quarkus-managed duplicated Vert.x context — deliberately, since that
 * ambient tracking is what lets {@code find} and {@code save} share one
 * transaction across separate port calls (see the plan's transaction-boundary
 * reasoning). {@link VertxContextSupport#subscribeAndAwait} is Quarkus's public,
 * documented way to establish that context and block a plain JUnit thread on the
 * result — hand-rolling one via {@code Vertx.getOrCreateContext()} produces a
 * context Panache's internal safety checks reject.
 */
@QuarkusTest
class AccountRepositoryPanacheTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Inject
    AccountRepository accountRepository;

    @Inject
    ReservationRepository reservationRepository;

    @Inject
    Mutiny.SessionFactory sessionFactory;

    private static Money usd(String amount) {
        return new Money(new BigDecimal(amount), USD);
    }

    /**
     * Seeding uses the raw {@link Mutiny.SessionFactory} directly, not the ambient
     * {@code Panache} helpers — the raw API needs no Vert.x context, so it works
     * from a plain JUnit thread (as DevServicesConnectivityTest already
     * established). It's a standalone, independently committed transaction, not
     * part of what's under test, so it doesn't need to share a session with the
     * repository calls that follow.
     */
    private void seedAccount(String accountId, String amount) {
        sessionFactory
                .withTransaction(session ->
                        session.persist(new AccountEntity(accountId, "USD", new BigDecimal(amount))))
                .await().atMost(TIMEOUT);
    }

    private <T> T runOnVertxContext(Supplier<Uni<T>> operation) {
        try {
            return VertxContextSupport.subscribeAndAwait(operation);
        } catch (Throwable t) {
            if (t instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new RuntimeException(t);
        }
    }

    @Test
    void givenAnAccountRow_whenLoadingAndSaving_thenBalancesRoundTripWithoutScaleDrift() {
        String sourceId = "TEST-RT-SOURCE";
        String targetId = "TEST-RT-TARGET";
        seedAccount(sourceId, "300.00");
        seedAccount(targetId, "150.00");
        AccountId source = new AccountId(sourceId);
        AccountId target = new AccountId(targetId);
        TransactionId transactionId = new TransactionId("txn-roundtrip");

        ReserveResult result = runOnVertxContext(
                () -> Panache.withTransaction(() -> reserve(source, target, transactionId, usd("50.00"))));
        assertThat(result).isInstanceOf(ReserveResult.Reserved.class);

        Account reloaded = runOnVertxContext(
                        () -> Panache.withTransaction(() -> accountRepository.findForUpdate(Set.of(source))))
                .get(source);
        assertThat(reloaded.available()).isEqualTo(usd("250.00"));
        assertThat(reloaded.reserved()).isEqualTo(usd("50.00"));
    }


    @Test
    void givenTheSeededCatalogue_whenTheApplicationStarts_thenAcc100Holds2000AndAcc200Holds500() {
        Map<AccountId, Account> accounts = runOnVertxContext(() -> Panache.withTransaction(() -> accountRepository.findForUpdate(
                Set.of(new AccountId("ACC-100"), new AccountId("ACC-200")))));

        assertThat(accounts.get(new AccountId("ACC-100")).available()).isEqualTo(usd("2000.00"));
        assertThat(accounts.get(new AccountId("ACC-200")).available()).isEqualTo(usd("500.00"));
    }

    private Uni<ReserveResult> reserve(AccountId source, AccountId target, TransactionId transactionId, Money amount) {
        return accountRepository.findForUpdate(Set.of(source, target)).chain(accounts -> {
            Account sourceAccount = accounts.get(source);
            Account targetAccount = accounts.get(target);
            ReserveResult result = sourceAccount.reserve(transactionId, amount);
            return switch (result) {
                case ReserveResult.Reserved reserved -> accountRepository
                        .save(new AccountPair(reserved.account(), targetAccount))
                        .chain(ignored -> reservationRepository.save(
                                new ReservationRecord(transactionId, source, target, amount, ReservationStatus.PENDING)))
                        .replaceWith(result);
                default -> Uni.createFrom().item(result);
            };
        });
    }

}
