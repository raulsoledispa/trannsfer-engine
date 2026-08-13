package org.bank.ledger.domain;

public record AccountId(String value) implements Comparable<AccountId> {

    public AccountId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("value must not be blank");
        }
    }

    @Override
    public int compareTo(AccountId other) {
        return value.compareTo(other.value);
    }
}
