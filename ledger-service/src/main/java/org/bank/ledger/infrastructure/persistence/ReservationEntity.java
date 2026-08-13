package org.bank.ledger.infrastructure.persistence;

import io.quarkus.hibernate.reactive.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Storage record, deliberately anemic (CLAUDE.md: persistence entities hold no
 * rules). Never deleted on confirm — the ledger keeps its audit trail; see
 * {@link Status}.
 */
@Entity
@Table(name = "reservation")
public class ReservationEntity extends PanacheEntityBase {

    public enum Status {
        PENDING, CONFIRMED, COMPENSATED
    }

    @Id
    @Column(name = "transaction_id")
    public String transactionId;

    @Column(name = "source_account_id", nullable = false)
    public String sourceAccountId;

    @Column(name = "target_account_id", nullable = false)
    public String targetAccountId;

    @Column(name = "amount", nullable = false)
    public BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    public Status status;

    public ReservationEntity() {
    }

    public ReservationEntity(
            String transactionId,
            String sourceAccountId,
            String targetAccountId,
            BigDecimal amount,
            Status status) {
        this.transactionId = transactionId;
        this.sourceAccountId = sourceAccountId;
        this.targetAccountId = targetAccountId;
        this.amount = amount;
        this.status = status;
    }
}
