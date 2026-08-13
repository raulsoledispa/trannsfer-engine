package org.bank.orchestrator.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.test.junit.QuarkusTest;
import java.math.BigDecimal;
import java.util.Currency;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferCreation;
import org.bank.orchestrator.domain.TransferStatus;
import org.junit.jupiter.api.Test;
import jakarta.inject.Inject;

@QuarkusTest
class PostgresTransferRepositoryTest {

    private static final Currency USD = Currency.getInstance("USD");

    @Inject
    PostgresTransferRepository repository;

    @Test
    void givenANewTransfer_whenCreatingIt_thenItIsPersisted() {
        Transfer transfer = transfer("transfer-persistence-created");

        TransferCreation result = repository.createIfAbsent(transfer);

        assertThat(result).isEqualTo(new TransferCreation.Created());
        assertThat(repository.findBy(transfer.transactionId())).hasValueSatisfying(found -> {
            assertThat(found.transactionId()).isEqualTo(transfer.transactionId());
            assertThat(found.sourceAccountId()).isEqualTo(transfer.sourceAccountId());
            assertThat(found.targetAccountId()).isEqualTo(transfer.targetAccountId());
            assertThat(found.amount()).isEqualTo(transfer.amount());
            assertThat(found.status()).isEqualTo(TransferStatus.PENDING);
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
        repository.createIfAbsent(original);

        TransferCreation result = repository.createIfAbsent(conflicting);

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

        repository.save(pending);
        repository.save(reserved);

        assertThat(repository.findBy(pending.transactionId()))
                .hasValueSatisfying(found -> assertThat(found.status()).isEqualTo(TransferStatus.RESERVED));
    }

    private static Transfer transfer(String transactionId) {
        return Transfer.open(
                new TransactionId(transactionId),
                new AccountId("source-account"),
                new AccountId("target-account"),
                new Money(new BigDecimal("125.00"), USD));
    }
}
