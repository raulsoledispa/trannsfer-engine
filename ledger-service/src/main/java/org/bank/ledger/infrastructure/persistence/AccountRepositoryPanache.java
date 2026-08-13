package org.bank.ledger.infrastructure.persistence;

import io.quarkus.hibernate.reactive.panache.Panache;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bank.ledger.application.port.out.AccountPair;
import org.bank.ledger.application.port.out.AccountRepository;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.Money;
import org.hibernate.reactive.mutiny.Mutiny;

/**
 * Implements {@link AccountRepository} against Hibernate Reactive/Panache.
 * Every operation runs against one {@link Mutiny.Session}, sequenced with
 * {@code chain} rather than {@code Uni.join()} — a Mutiny session is not safe
 * for concurrent use, so parallel composition here would silently corrupt
 * results rather than merely being slower.
 *
 * <p>Locks are acquired in ascending {@link AccountId} order (ADR-004), which
 * is what {@link #sortedIds} exists to guarantee regardless of call order.
 */
@ApplicationScoped
public class AccountRepositoryPanache implements AccountRepository {

    @Override
    public Uni<Map<AccountId, Account>> findForUpdate(Set<AccountId> ids) {
        List<String> ordered = sortedIds(ids.stream().map(AccountId::value));
        return Panache.getSession()
                .chain(session -> sequentially(ordered, id -> lockAndLoad(session, id)))
                .map(accounts -> accounts.stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(Account::id, Function.identity())));
    }

    @Override
    public Uni<Void> save(AccountPair pair) {
        return Panache.getSession()
                .chain(session -> saveAccount(session, pair.source())
                        .chain(ignored -> saveAccount(session, pair.target())))
                .replaceWithVoid();
    }

    private Uni<Account> lockAndLoad(Mutiny.Session session, String accountId) {
        return session.find(AccountEntity.class, accountId, LockModeType.PESSIMISTIC_WRITE)
                .chain(entity -> entity == null
                        ? Uni.createFrom().<Account>nullItem()
                        : pendingReservationsFor(session, accountId)
                                .map(reservations -> AccountMapper.toDomain(entity, reservations)));
    }

    private Uni<List<ReservationEntity>> pendingReservationsFor(Mutiny.Session session, String accountId) {
        return session.createQuery(
                        "from ReservationEntity where sourceAccountId = :id and status = :status",
                        ReservationEntity.class)
                .setParameter("id", accountId)
                .setParameter("status", ReservationEntity.Status.PENDING)
                .getResultList();
    }

    private Uni<AccountEntity> saveAccount(Mutiny.Session session, Account account) {
        return session.find(AccountEntity.class, account.id().value())
                .chain(entity -> {
                    AccountMapper.applyBalance(account, entity);
                    return session.persist(entity).replaceWith(entity);
                });
    }

    private static List<String> sortedIds(Stream<String> ids) {
        return ids.sorted().toList();
    }

    /**
     * Runs {@code operation} once per item, strictly in order, each starting only
     * after the previous one resolves — required because a single {@link Mutiny.Session}
     * cannot service concurrent operations, and because ADR-004's ordered-locking
     * discipline depends on lock requests actually being issued in ascending order,
     * not merely composed that way.
     */
    private static <T, R> Uni<List<R>> sequentially(List<T> items, Function<T, Uni<R>> operation) {
        Uni<List<R>> accumulator = Uni.createFrom().item(ArrayList::new);
        for (T item : items) {
            accumulator = accumulator.chain(list -> operation.apply(item).map(result -> {
                list.add(result);
                return list;
            }));
        }
        return accumulator;
    }
}
