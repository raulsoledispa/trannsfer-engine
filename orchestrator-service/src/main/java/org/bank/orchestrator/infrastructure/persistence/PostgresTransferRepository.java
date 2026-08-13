package org.bank.orchestrator.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.Optional;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferAuditEvent;
import org.bank.orchestrator.domain.TransferCreation;
import org.bank.orchestrator.domain.TransferRepository;

@ApplicationScoped
public class PostgresTransferRepository implements TransferRepository, PanacheRepositoryBase<TransferEntity, String> {

    @Override
    @Transactional
    public TransferCreation createIfAbsent(Transfer transfer, TransferAuditEvent auditEvent) {
        int inserted = getEntityManager()
                .createNativeQuery("""
                        insert into transfer_record (
                            transaction_id, source_account_id, target_account_id, amount, currency, status, version
                        ) values (?1, ?2, ?3, ?4, ?5, ?6, 0)
                        on conflict (transaction_id) do nothing
                        """)
                .setParameter(1, transfer.transactionId().value())
                .setParameter(2, transfer.sourceAccountId().value())
                .setParameter(3, transfer.targetAccountId().value())
                .setParameter(4, transfer.amount().amount())
                .setParameter(5, transfer.amount().currency().getCurrencyCode())
                .setParameter(6, transfer.status().name())
                .executeUpdate();
        if (inserted == 1) {
            getEntityManager().persist(TransferAuditEventMapper.toEntity(auditEvent));
            return new TransferCreation.Created();
        }
        return findBy(transfer.transactionId())
                .<TransferCreation>map(TransferCreation.AlreadyExists::new)
                .orElseThrow(() -> new IllegalStateException("transfer was not inserted and cannot be found"));
    }

    @Override
    @Transactional
    public void save(Transfer transfer, TransferAuditEvent auditEvent) {
        findByIdOptional(transfer.transactionId().value()).ifPresentOrElse(
                entity -> TransferEntityMapper.apply(transfer, entity),
                () -> persist(TransferEntityMapper.toEntity(transfer)));
        getEntityManager().persist(TransferAuditEventMapper.toEntity(auditEvent));
    }

    @Override
    public Optional<Transfer> findBy(TransactionId transactionId) {
        return findByIdOptional(transactionId.value()).map(TransferEntityMapper::toDomain);
    }
}
