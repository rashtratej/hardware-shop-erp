CREATE TABLE invoice_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    invoice_id UUID NOT NULL
        REFERENCES invoices(id) ON DELETE RESTRICT,

    amount NUMERIC(14,2) NOT NULL
        CHECK (amount > 0),

    payment_method VARCHAR(20) NOT NULL
        CHECK (payment_method IN
            ('CASH', 'UPI', 'BANK_TRANSFER', 'CARD', 'CHEQUE', 'OTHER')),

    payment_reference VARCHAR(100),

    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    received_by UUID NOT NULL
        REFERENCES app_users(id) ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uq_invoice_payment_reference
    ON invoice_payments(invoice_id, lower(payment_reference))
    WHERE payment_reference IS NOT NULL;

CREATE INDEX idx_invoice_payments_invoice_received
    ON invoice_payments(invoice_id, received_at);
