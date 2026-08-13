package org.bank.ledger.domain;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Account {

    private final AccountId id;
    private final Money available;
    private final Map<TransactionId, Reservation> reservations;

    private Account(AccountId id, Money available, Map<TransactionId, Reservation> reservations) {
        this.id = id;
        this.available = available;
        this.reservations = reservations;
    }

    public static Account open(AccountId id, Money initialAvailable) {
        return new Account(id, initialAvailable, Map.of());
    }

    /**
     * Rebuilds an account from persisted state, including whatever reservations
     * were still PENDING when it was stored. Distinct from {@link #open} because
     * a freshly opened account can never have reservations against it yet.
     */
    public static Account reconstitute(AccountId id, Money available, List<Reservation> pendingReservations) {
        Map<TransactionId, Reservation> reservations = new HashMap<>();
        for (Reservation reservation : pendingReservations) {
            if (reservations.putIfAbsent(reservation.transactionId(), reservation) != null) {
                throw new IllegalArgumentException(
                        "duplicate reservation for transaction " + reservation.transactionId());
            }
        }
        return new Account(id, available, Map.copyOf(reservations));
    }

    public AccountId id() {
        return id;
    }

    public Money available() {
        return available;
    }

    public Money reserved() {
        return reservations.values().stream()
                .map(Reservation::amount)
                .reduce(Money.zero(available.currency()), Money::add);
    }

    public Money total() {
        return available.add(reserved());
    }

    public ReserveResult reserve(TransactionId transactionId, Money amount) {
        Reservation existing = reservations.get(transactionId);
        if (existing != null) {
            if (!existing.amount().equals(amount)) {
                throw new IllegalArgumentException(
                        "transaction " + transactionId + " already reserved for " + existing.amount()
                                + ", cannot re-reserve for " + amount);
            }
            return new ReserveResult.Reserved(this, transactionId, existing.amount());
        }
        if (available.isLessThan(amount)) {
            return new ReserveResult.InsufficientFunds(available, amount);
        }

        Money newAvailable = available.subtract(amount);
        Map<TransactionId, Reservation> newReservations = withReservation(
                new Reservation(transactionId, amount));
        Account after = new Account(id, newAvailable, newReservations);
        return new ReserveResult.Reserved(after, transactionId, amount);
    }

    public ConfirmResult confirm(TransactionId transactionId) {
        Reservation reservation = reservations.get(transactionId);
        if (reservation == null) {
            return new ConfirmResult.NotReserved(transactionId);
        }

        Account after = new Account(id, available, withoutReservation(transactionId));
        return new ConfirmResult.Confirmed(after, transactionId, reservation.amount());
    }

    public Account credit(Money amount) {
        return new Account(id, available.add(amount), reservations);
    }

    public ReleaseResult release(TransactionId transactionId) {
        Reservation reservation = reservations.get(transactionId);
        if (reservation == null) {
            return new ReleaseResult.NothingToRelease(transactionId);
        }

        Money newAvailable = available.add(reservation.amount());
        Account after = new Account(id, newAvailable, withoutReservation(transactionId));
        return new ReleaseResult.Released(after, transactionId, reservation.amount());
    }

    private Map<TransactionId, Reservation> withReservation(Reservation reservation) {
        Map<TransactionId, Reservation> copy = new HashMap<>(reservations);
        copy.put(reservation.transactionId(), reservation);
        return Map.copyOf(copy);
    }

    private Map<TransactionId, Reservation> withoutReservation(TransactionId transactionId) {
        Map<TransactionId, Reservation> copy = new HashMap<>(reservations);
        copy.remove(transactionId);
        return Map.copyOf(copy);
    }
}
