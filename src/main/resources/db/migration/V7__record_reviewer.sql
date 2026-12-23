-- The reviewer who approved or rejected a held transfer.
ALTER TABLE transfers ADD COLUMN decided_by VARCHAR(255);

-- Reviews from before there was a login.
UPDATE transfers SET decided_by = 'unknown' WHERE decided_at IS NOT NULL;

ALTER TABLE transfers ADD CONSTRAINT decision_has_reviewer
    CHECK ((decided_at IS NULL) = (decided_by IS NULL));
