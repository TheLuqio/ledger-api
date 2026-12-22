CREATE TABLE accounts (
    id            UUID         PRIMARY KEY,
    owner_name    VARCHAR(100) NOT NULL,
    type          VARCHAR(20)  NOT NULL CHECK (type IN ('CUSTOMER', 'SYSTEM')),
    currency      VARCHAR(3)   NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    status        VARCHAR(20)  NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
    balance_minor BIGINT       NOT NULL DEFAULT 0,
    version       BIGINT       NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Only system funding accounts may go negative.
    CONSTRAINT customer_balance_not_negative CHECK (type = 'SYSTEM' OR balance_minor >= 0)
);

-- One funding account per currency. A currency is supported if it has one.
CREATE UNIQUE INDEX one_system_account_per_currency ON accounts (currency) WHERE type = 'SYSTEM';

INSERT INTO accounts (id, owner_name, type, currency, status) VALUES
    ('00000000-0000-0000-0000-000000000001', 'System funding EUR', 'SYSTEM', 'EUR', 'ACTIVE'),
    ('00000000-0000-0000-0000-000000000002', 'System funding USD', 'SYSTEM', 'USD', 'ACTIVE'),
    ('00000000-0000-0000-0000-000000000003', 'System funding GBP', 'SYSTEM', 'GBP', 'ACTIVE');
