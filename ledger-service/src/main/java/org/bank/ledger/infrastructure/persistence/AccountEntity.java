package org.bank.ledger.infrastructure.persistence;

import io.quarkus.hibernate.reactive.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Storage record, deliberately anemic (CLAUDE.md: persistence entities hold no
 * rules). Mapped to and from {@link org.bank.ledger.domain.Account} by
 * {@link AccountMapper} — the only place both vocabularies appear.
 */
@Entity
@Table(name = "account")
public class AccountEntity extends PanacheEntityBase {

    @Id
    @Column(name = "account_id")
    public String accountId;

    @Column(name = "currency", nullable = false)
    public String currency;

    @Column(name = "available_amount", nullable = false)
    public BigDecimal availableAmount;

    public AccountEntity() {
    }

    public AccountEntity(String accountId, String currency, BigDecimal availableAmount) {
        this.accountId = accountId;
        this.currency = currency;
        this.availableAmount = availableAmount;
    }
}
