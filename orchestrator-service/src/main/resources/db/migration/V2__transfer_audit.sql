ALTER TABLE transfer_record DROP CONSTRAINT transfer_record_status_check;

ALTER TABLE transfer_record ADD CONSTRAINT transfer_record_status_check CHECK (status IN (
    'PENDING',
    'LEDGER_UNAVAILABLE',
    'RESERVED',
    'COMPLETED',
    'REJECTED',
    'CANCELLED_COMPENSATED',
    'COMPENSATION_FAILED'
));

CREATE TABLE transfer_audit_event (
    event_id UUID PRIMARY KEY,
    transaction_id VARCHAR(64) NOT NULL REFERENCES transfer_record(transaction_id),
    occurred_at TIMESTAMPTZ NOT NULL,
    previous_status VARCHAR(32),
    new_status VARCHAR(32) NOT NULL,
    step VARCHAR(16) NOT NULL,
    outcome VARCHAR(32) NOT NULL,
    failure_code VARCHAR(32),
    trace_id VARCHAR(64) NOT NULL
);

CREATE INDEX transfer_audit_event_transaction_occurred_idx
    ON transfer_audit_event (transaction_id, occurred_at);
