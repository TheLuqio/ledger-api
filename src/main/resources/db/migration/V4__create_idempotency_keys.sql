CREATE TABLE idempotency_keys (
    idempotency_key VARCHAR(255) PRIMARY KEY,
    request_hash    VARCHAR(64)  NOT NULL,
    -- Null only while the transaction that claimed the key is still running.
    transfer_id     UUID         REFERENCES transfers (id),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
