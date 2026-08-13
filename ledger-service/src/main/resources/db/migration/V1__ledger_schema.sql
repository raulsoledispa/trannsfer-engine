-- ADR-004: PostgreSQL, one ACID transaction per Saga step. Duplicate steps are
-- rejected by a unique constraint (here: the primary key on transaction_id),
-- not by application logic.

CREATE TABLE account (
    account_id       VARCHAR(64) PRIMARY KEY,
    currency         VARCHAR(3)  NOT NULL,
    available_amount NUMERIC(19, 2) NOT NULL CHECK (available_amount >= 0)
);

-- Reservations are never deleted on confirm — the ledger keeps its audit
-- trail. status transitions PENDING -> CONFIRMED or PENDING -> COMPENSATED,
-- never backwards.
CREATE TABLE reservation (
    transaction_id     VARCHAR(64) PRIMARY KEY,
    source_account_id  VARCHAR(64) NOT NULL REFERENCES account (account_id),
    target_account_id  VARCHAR(64) NOT NULL REFERENCES account (account_id),
    amount             NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    status             VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'COMPENSATED'))
);

-- findForUpdate / findPairByTransactionForUpdate lock rows in ascending
-- account_id order (ADR-004); this index is what makes that lookup a single
-- indexed scan instead of a sequential scan under lock.
CREATE INDEX idx_reservation_source_account ON reservation (source_account_id);
CREATE INDEX idx_reservation_target_account ON reservation (target_account_id);
