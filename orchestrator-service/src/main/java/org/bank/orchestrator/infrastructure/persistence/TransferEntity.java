package org.bank.orchestrator.infrastructure.persistence;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;

@Entity
@Table(name = "transfer_record")
public class TransferEntity extends PanacheEntityBase {

    @Id
    @Column(name = "transaction_id", nullable = false, updatable = false)
    public String transactionId;

    @Column(name = "source_account_id", nullable = false, updatable = false)
    public String sourceAccountId;

    @Column(name = "target_account_id", nullable = false, updatable = false)
    public String targetAccountId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2, updatable = false)
    public BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    public String currency;

    @Column(name = "status", nullable = false, length = 32)
    public String status;

    @Version
    @Column(name = "version", nullable = false)
    public long version;

    public TransferEntity() {
    }

    public TransferEntity(
            String transactionId,
            String sourceAccountId,
            String targetAccountId,
            BigDecimal amount,
            String currency,
            String status) {
        this.transactionId = transactionId;
        this.sourceAccountId = sourceAccountId;
        this.targetAccountId = targetAccountId;
        this.amount = amount;
        this.currency = currency;
        this.status = status;
    }
}
