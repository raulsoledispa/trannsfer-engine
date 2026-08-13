package org.bank.orchestrator.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.Optional;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferRepository;

@ApplicationScoped
public class PostgresTransferRepository implements TransferRepository, PanacheRepositoryBase<TransferEntity, String> {

    @Override
    @Transactional
    public void save(Transfer transfer) {
        findByIdOptional(transfer.transactionId().value()).ifPresentOrElse(
                entity -> TransferEntityMapper.apply(transfer, entity),
                () -> persist(TransferEntityMapper.toEntity(transfer)));
    }

    @Override
    public Optional<Transfer> findBy(TransactionId transactionId) {
        return findByIdOptional(transactionId.value()).map(TransferEntityMapper::toDomain);
    }
}
