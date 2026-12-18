-- Ensure every payment allocation belongs to the same customer
-- as the invoice receiving the allocation.

ALTER TABLE payment_allocations
    ADD COLUMN customer_id UUID;

UPDATE payment_allocations pa
SET customer_id = i.customer_id
FROM invoices i
WHERE i.id = pa.invoice_id;

ALTER TABLE payment_allocations
    ALTER COLUMN customer_id SET NOT NULL;

-- PostgreSQL requires a unique referenced column combination
-- for the composite foreign key.
CREATE UNIQUE INDEX uq_invoices_id_customer_id
    ON invoices (id, customer_id);

ALTER TABLE payment_allocations
    ADD CONSTRAINT fk_payment_allocations_invoice_customer
    FOREIGN KEY (invoice_id, customer_id)
    REFERENCES invoices (id, customer_id)
    ON DELETE RESTRICT;

CREATE INDEX idx_payment_allocations_customer_invoice
    ON payment_allocations (customer_id, invoice_id);
