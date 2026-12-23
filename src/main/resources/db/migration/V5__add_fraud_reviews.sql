ALTER TABLE transfers DROP CONSTRAINT transfers_status_check;
ALTER TABLE transfers ADD CONSTRAINT transfers_status_check
    CHECK (status IN ('COMPLETED', 'HELD', 'REJECTED'));

-- When a held transfer was approved or rejected.
ALTER TABLE transfers ADD COLUMN decided_at TIMESTAMPTZ;

CREATE INDEX transfers_by_sender ON transfers (from_account_id, created_at);
CREATE INDEX held_transfers ON transfers (created_at) WHERE status = 'HELD';

-- Why a transfer was held. One transfer can break several rules.
CREATE TABLE fraud_flags (
    transfer_id UUID         NOT NULL REFERENCES transfers (id),
    rule        VARCHAR(50)  NOT NULL,
    detail      VARCHAR(255) NOT NULL,
    PRIMARY KEY (transfer_id, rule)
);
