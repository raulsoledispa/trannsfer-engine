CREATE TABLE transfer_record (
    transaction_id VARCHAR(64) PRIMARY KEY,
    source_account_id VARCHAR(64) NOT NULL,
    target_account_id VARCHAR(64) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount >= 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN (
        'PENDING',
        'RESERVED',
        'COMPLETED',
        'REJECTED',
        'CANCELLED_COMPENSATED',
        'COMPENSATION_FAILED'
    )),
    version BIGINT NOT NULL DEFAULT 0
);
