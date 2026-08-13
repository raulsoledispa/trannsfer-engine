package org.bank.orchestrator.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.test.junit.QuarkusTest;
import java.math.BigDecimal;
import java.util.Currency;
import java.time.Instant;
import java.util.Optional;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferAuditEvent;
import org.bank.orchestrator.domain.TransferCreation;
import org.bank.orchestrator.domain.TransferStatus;
import org.bank.orchestrator.domain.SagaStep;
import org.bank.orchestrator.domain.AuditOutcome;
import org.bank.orchestrator.domain.TraceId;
import org.junit.jupiter.api.Test;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

@QuarkusTest
class PostgresTransferRepositoryTest {

    private static final Currency USD = Currency.getInstance("USD");

    @Inject
    PostgresTransferRepository repository;

    @Inject
    EntityManager entityManager;

    @Test
    void givenANewTransfer_whenCreatingIt_thenItIsPersisted() {
        Transfer transfer = transfer("transfer-persistence-created");

        TransferCreation result = repository.createIfAbsent(transfer, openedAuditEvent(transfer));

        assertThat(result).isEqualTo(new TransferCreation.Created());
        assertThat(repository.findBy(transfer.transactionId())).hasValueSatisfying(found -> {
            assertThat(found.transactionId()).isEqualTo(transfer.transactionId());
            assertThat(found.sourceAccountId()).isEqualTo(transfer.sourceAccountId());
            assertThat(found.targetAccountId()).isEqualTo(transfer.targetAccountId());
            assertThat(found.amount()).isEqualTo(transfer.amount());
            assertThat(found.status()).isEqualTo(TransferStatus.PENDING);
        });
        assertThat(auditEventsFor(transfer.transactionId())).singleElement().satisfies(event -> {
            assertThat(event.previousStatus).isNull();
            assertThat(event.newStatus).isEqualTo("PENDING");
            assertThat(event.step).isEqualTo("INITIATION");
            assertThat(event.outcome).isEqualTo("SUCCEEDED");
        });
    }

    @Test
    void givenAnExistingTransfer_whenCreatingItAgain_thenThePersistedTransferIsReturnedWithoutChangingIt() {
        Transfer original = transfer("transfer-persistence-duplicate");
        Transfer conflicting = Transfer.open(
                original.transactionId(),
                new AccountId("another-source-account"),
                original.targetAccountId(),
                original.amount());
        repository.createIfAbsent(original, openedAuditEvent(original));

        TransferCreation result = repository.createIfAbsent(conflicting, openedAuditEvent(conflicting));

        assertThat(result).isInstanceOf(TransferCreation.AlreadyExists.class);
        Transfer existing = ((TransferCreation.AlreadyExists) result).transfer();
        assertThat(existing.transactionId()).isEqualTo(original.transactionId());
        assertThat(existing.sourceAccountId()).isEqualTo(original.sourceAccountId());
        assertThat(existing.targetAccountId()).isEqualTo(original.targetAccountId());
        assertThat(existing.amount()).isEqualTo(original.amount());
    }

    @Test
    void givenAPersistedTransfer_whenSavingANewState_thenTheLatestStateIsReturned() {
        Transfer pending = transfer("transfer-persistence-updated");
        Transfer reserved = pending.fundsReserved();

        repository.createIfAbsent(pending, openedAuditEvent(pending));
        repository.save(reserved, transitionAuditEvent(pending, reserved));

        assertThat(repository.findBy(pending.transactionId()))
                .hasValueSatisfying(found -> assertThat(found.status()).isEqualTo(TransferStatus.RESERVED));
        assertThat(auditEventsFor(pending.transactionId())).hasSize(2);
    }

    private static Transfer transfer(String transactionId) {
        return Transfer.open(
                new TransactionId(transactionId),
                new AccountId("source-account"),
                new AccountId("target-account"),
                new Money(new BigDecimal("125.00"), USD));
    }

    private static TransferAuditEvent openedAuditEvent(Transfer transfer) {
        return new TransferAuditEvent(
                transfer.transactionId(),
                Optional.empty(),
                transfer.status(),
                SagaStep.INITIATION,
                AuditOutcome.SUCCEEDED,
                Optional.empty(),
                new TraceId("trace-1"),
                Instant.now());
    }

    private static TransferAuditEvent transitionAuditEvent(Transfer previous, Transfer next) {
        return new TransferAuditEvent(
                next.transactionId(),
                Optional.of(previous.status()),
                next.status(),
                SagaStep.RESERVE,
                AuditOutcome.SUCCEEDED,
                Optional.empty(),
                new TraceId("trace-1"),
                Instant.now());
    }

    private java.util.List<TransferAuditEventEntity> auditEventsFor(TransactionId transactionId) {
        return entityManager
                .createQuery(
                        "from TransferAuditEventEntity where transactionId = :transactionId order by occurredAt",
                        TransferAuditEventEntity.class)
                .setParameter("transactionId", transactionId.value())
                .getResultList();
    }
}
