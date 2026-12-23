-- The user the account belongs to: the "sub" claim of the login token.
ALTER TABLE accounts ADD COLUMN owner_id VARCHAR(255);

-- Accounts opened before there was a login belong to nobody. No token has this subject.
UPDATE accounts SET owner_id = 'unassigned' WHERE type = 'CUSTOMER';

ALTER TABLE accounts ADD CONSTRAINT customer_account_has_owner
    CHECK (type = 'SYSTEM' OR owner_id IS NOT NULL);
