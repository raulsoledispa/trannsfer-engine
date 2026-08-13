package org.bank.ledger.application.port.out;

import io.smallrye.mutiny.Uni;
import java.util.Optional;
import org.bank.ledger.domain.TransactionId;

public interface ReservationRepository {

    Uni<Optional<ReservationLookup>> findByTransactionForUpdate(TransactionId transactionId);

    Uni<Void> save(ReservationRecord reservation);
}
