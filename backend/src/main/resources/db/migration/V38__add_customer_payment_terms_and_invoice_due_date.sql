-- Customer-level default payment terms.
ALTER TABLE customers
    ADD COLUMN payment_terms_days INTEGER NOT NULL DEFAULT 0;

ALTER TABLE customers
    ADD CONSTRAINT chk_customers_payment_terms_days
    CHECK (payment_terms_days IN (0, 7, 15, 30, 45, 60));

-- Snapshot the due date on each invoice.
-- Existing invoices retain the immediate-payment assumption.
ALTER TABLE invoices
    ADD COLUMN due_date DATE;

UPDATE invoices
SET due_date = (invoice_date AT TIME ZONE 'Asia/Kolkata')::DATE;

ALTER TABLE invoices
    ALTER COLUMN due_date SET NOT NULL;

ALTER TABLE invoices
    ADD CONSTRAINT chk_invoices_due_date
    CHECK (due_date >= (invoice_date AT TIME ZONE 'Asia/Kolkata')::DATE);

CREATE INDEX idx_invoices_status_due_date
    ON invoices (document_status, due_date);
