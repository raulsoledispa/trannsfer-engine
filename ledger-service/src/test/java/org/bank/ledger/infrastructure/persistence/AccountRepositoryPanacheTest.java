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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.application.port.out.ReservationLookup;
import org.bank.ledger.application.port.out.ReservationRecord;
import org.bank.ledger.application.port.out.ReservationStatus;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.ConfirmResult;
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
    AccountRepository repository;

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
                        () -> Panache.withTransaction(() -> repository.findForUpdate(Set.of(source))))
                .get(source);
        assertThat(reloaded.available()).isEqualTo(usd("250.00"));
        assertThat(reloaded.reserved()).isEqualTo(usd("50.00"));
    }

    /**
     * Proves pessimistic locking is genuinely happening — not silently downgraded to
     * an ordinary SELECT. The ordering guarantee itself (ascending by AccountId,
     * ADR-004) is proven empirically by the deadlock test below, since Hibernate's
     * SQL log records the parameterized statement text, not bound values, so which
     * specific row a given "for update" statement targets isn't recoverable from it.
     */
    @Test
    void givenTwoAccountIds_whenLockingForUpdate_thenAPessimisticWriteLockIsEmitted() {
        seedAccount("TEST-LOCK-B", "100.00");
        seedAccount("TEST-LOCK-A", "100.00");

        List<String> sqlStatements = java.util.Collections.synchronizedList(new ArrayList<>());
        Handler captor = sqlCaptor(sqlStatements);
        Logger sqlLogger = Logger.getLogger("org.hibernate.SQL");
        java.util.logging.Level originalLevel = sqlLogger.getLevel();
        sqlLogger.setLevel(java.util.logging.Level.ALL);
        captor.setLevel(java.util.logging.Level.ALL);
        sqlLogger.addHandler(captor);
        try {
            runOnVertxContext(() -> Panache.withTransaction(() -> repository.findForUpdate(
                    Set.of(new AccountId("TEST-LOCK-B"), new AccountId("TEST-LOCK-A")))));
        } finally {
            sqlLogger.removeHandler(captor);
            sqlLogger.setLevel(originalLevel);
        }

        // PostgreSQL's PESSIMISTIC_WRITE clause is "for update of" or, as Hibernate 7
        // emits it here, the weaker "for no key update of" — both are real row locks;
        // "update of" is the substring common to both. Concatenated rather than
        // per-record, in case Hibernate's SQL formatter splits one logical statement
        // across multiple log calls.
        String allSql = String.join("\n", sqlStatements)
                .replaceAll("\\u001B\\[[;\\d]*m", "")
                .toLowerCase();
        assertThat(allSql)
                .as("SQL statements logged while acquiring locks: %s", sqlStatements)
                .containsPattern("for\\s+(?:no\\s+key\\s+)?update\\s+of");
    }

    @Test
    void givenOpposingConcurrentTransfers_whenReservingBothDirections_thenNoDeadlockOccursAndTotalIsConserved() {
        String idA = "TEST-DEADLOCK-A";
        String idB = "TEST-DEADLOCK-B";
        seedAccount(idA, "1000.00");
        seedAccount(idB, "1000.00");
        AccountId a = new AccountId(idA);
        AccountId b = new AccountId(idB);

        ExecutorService executor = Executors.newFixedThreadPool(20);
        try {
            List<CompletableFuture<ReserveResult>> futures = IntStream.range(0, 20)
                    .mapToObj(i -> {
                        TransactionId transactionId = new TransactionId("txn-deadlock-" + i);
                        Supplier<Uni<ReserveResult>> operation = i % 2 == 0
                                ? () -> Panache.withTransaction(() -> reserve(a, b, transactionId, usd("10.00")))
                                : () -> Panache.withTransaction(() -> reserve(b, a, transactionId, usd("10.00")));
                        return CompletableFuture.supplyAsync(() -> runOnVertxContext(operation), executor);
                    })
                    .toList();

            List<ReserveResult> results = futures.stream()
                    .map(future -> future.orTimeout(TIMEOUT.getSeconds(), TimeUnit.SECONDS).join())
                    .toList();

            assertThat(results).allSatisfy(result -> assertThat(result).isInstanceOf(ReserveResult.Reserved.class));
        } finally {
            executor.shutdown();
        }

        Money totalAfter = runOnVertxContext(() -> Panache.withTransaction(() -> repository.findForUpdate(Set.of(a, b))))
                .values().stream()
                .map(Account::total)
                .reduce(Money::add)
                .orElseThrow();
        assertThat(totalAfter).isEqualTo(usd("2000.00"));
    }

    @Test
    void givenASavedReservation_whenConfirming_thenTheStatusMovesToConfirmedAndBalancesMove() {
        String sourceId = "TEST-CONFIRM-SOURCE";
        String targetId = "TEST-CONFIRM-TARGET";
        seedAccount(sourceId, "1000.00");
        seedAccount(targetId, "500.00");
        AccountId source = new AccountId(sourceId);
        AccountId target = new AccountId(targetId);
        TransactionId transactionId = new TransactionId("txn-confirm-adapter");
        runOnVertxContext(() -> Panache.withTransaction(() -> reserve(source, target, transactionId, usd("100.00"))));

        ConfirmResult result = runOnVertxContext(() -> Panache.withTransaction(() -> confirm(transactionId)));

        assertThat(result).isInstanceOf(ConfirmResult.Confirmed.class);
        ReservationEntity.Status status = runOnVertxContext(() -> Panache.withTransaction(() -> Panache.getSession()
                .chain(session -> session.find(ReservationEntity.class, transactionId.value()))
                .map(entity -> entity.status)));
        assertThat(status).isEqualTo(ReservationEntity.Status.CONFIRMED);

        Account reloadedTarget = runOnVertxContext(
                        () -> Panache.withTransaction(() -> repository.findForUpdate(Set.of(target))))
                .get(target);
        assertThat(reloadedTarget.available()).isEqualTo(usd("600.00"));
    }

    @Test
    void givenTheSeededCatalogue_whenTheApplicationStarts_thenAcc100Holds2000AndAcc200Holds500() {
        Map<AccountId, Account> accounts = runOnVertxContext(() -> Panache.withTransaction(() -> repository.findForUpdate(
                Set.of(new AccountId("ACC-100"), new AccountId("ACC-200")))));

        assertThat(accounts.get(new AccountId("ACC-100")).available()).isEqualTo(usd("2000.00"));
        assertThat(accounts.get(new AccountId("ACC-200")).available()).isEqualTo(usd("500.00"));
    }

    private Uni<ReserveResult> reserve(AccountId source, AccountId target, TransactionId transactionId, Money amount) {
        return repository.findForUpdate(Set.of(source, target)).chain(accounts -> {
            Account sourceAccount = accounts.get(source);
            Account targetAccount = accounts.get(target);
            ReserveResult result = sourceAccount.reserve(transactionId, amount);
            return switch (result) {
                case ReserveResult.Reserved reserved -> repository
                        .save(
                                new AccountPair(reserved.account(), targetAccount),
                                new ReservationRecord(transactionId, source, target, amount, ReservationStatus.PENDING))
                        .replaceWith(result);
                default -> Uni.createFrom().item(result);
            };
        });
    }

    private Uni<ConfirmResult> confirm(TransactionId transactionId) {
        return repository.findPairByTransactionForUpdate(transactionId).chain(lookup -> {
            ReservationLookup found = lookup.orElseThrow();
            ConfirmResult result = found.accounts().source().confirm(transactionId);
            return switch (result) {
                case ConfirmResult.Confirmed confirmed -> repository
                        .save(
                                new AccountPair(
                                        confirmed.account(), found.accounts().target().credit(confirmed.confirmedAmount())),
                                new ReservationRecord(
                                        transactionId,
                                        found.accounts().source().id(),
                                        found.accounts().target().id(),
                                        confirmed.confirmedAmount(),
                                        ReservationStatus.CONFIRMED))
                        .replaceWith(result);
                default -> Uni.createFrom().item(result);
            };
        });
    }

    private static Handler sqlCaptor(List<String> statements) {
        return new Handler() {
            @Override
            public void publish(LogRecord record) {
                statements.add(record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
    }
}
