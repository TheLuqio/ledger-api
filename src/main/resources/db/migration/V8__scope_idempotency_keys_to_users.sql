-- Each user has their own keys, so two users can use the same key without a clash.
ALTER TABLE idempotency_keys ADD COLUMN user_id VARCHAR(255) NOT NULL DEFAULT 'unassigned';
ALTER TABLE idempotency_keys ALTER COLUMN user_id DROP DEFAULT;

ALTER TABLE idempotency_keys DROP CONSTRAINT idempotency_keys_pkey;
ALTER TABLE idempotency_keys ADD PRIMARY KEY (user_id, idempotency_key);
