package org.bank.orchestrator.infrastructure.persistence;

import java.util.Currency;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferStatus;

final class TransferEntityMapper {

    private TransferEntityMapper() {
    }

    static TransferEntity toEntity(Transfer transfer) {
        return new TransferEntity(
                transfer.transactionId().value(),
                transfer.sourceAccountId().value(),
                transfer.targetAccountId().value(),
                transfer.amount().amount(),
                transfer.amount().currency().getCurrencyCode(),
                transfer.status().name());
    }

    static Transfer toDomain(TransferEntity entity) {
        return Transfer.reconstitute(
                new TransactionId(entity.transactionId),
                new AccountId(entity.sourceAccountId),
                new AccountId(entity.targetAccountId),
                new Money(entity.amount, Currency.getInstance(entity.currency)),
                TransferStatus.valueOf(entity.status));
    }

    static void apply(Transfer transfer, TransferEntity entity) {
        entity.status = transfer.status().name();
    }
}
