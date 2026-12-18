-- Remove the case-sensitive unique constraint.
ALTER TABLE supplier_bills
    DROP CONSTRAINT uq_supplier_bill_invoice_number;

-- Enforce case-insensitive invoice-number uniqueness per supplier.
CREATE UNIQUE INDEX uq_supplier_bill_invoice_number_ci
    ON supplier_bills (
                       supplier_id,
                       lower(supplier_invoice_number)
        );