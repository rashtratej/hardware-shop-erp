ALTER TABLE credit_note_applications
    ADD COLUMN idempotency_key UUID;

CREATE UNIQUE INDEX uq_credit_note_applications_idempotency_key
    ON credit_note_applications(idempotency_key)
    WHERE idempotency_key IS NOT NULL;