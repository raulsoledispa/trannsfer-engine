package org.bank.ledger.application.port.out;

/**
 * What {@code findPairByTransactionForUpdate} returns when the transaction is
 * known: the accounts, locked, plus the reservation's currently stored status.
 * The status matters beyond just building {@code accounts} — a retried confirm
 * on an already-{@code CONFIRMED} reservation must answer idempotently rather
 * than fall through to {@code NotReserved}, which would read as "never
 * reserved" to a caller and risk compensating a transfer that already
 * completed (ADR-005: retries happen on unknown answers).
 */
public record ReservationLookup(ReservationRecord reservation, AccountPair accounts) {
}
