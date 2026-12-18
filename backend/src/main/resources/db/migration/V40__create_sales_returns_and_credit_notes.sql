-- V40: Sales returns, GST credit notes, customer credit and refunds.
-- Original invoices and invoice lines remain immutable.

-- Sequential document numbering.
CREATE TABLE sales_return_number_counters (
    financial_year CHAR(9) PRIMARY KEY,
    last_number BIGINT NOT NULL DEFAULT 0 CHECK (last_number >= 0),
    CONSTRAINT chk_sales_return_counter_fy CHECK (
        financial_year ~ '^[0-9]{4}-[0-9]{4}$'
        AND substring(financial_year, 6, 4)::INTEGER =
            substring(financial_year, 1, 4)::INTEGER + 1
    )
);

CREATE TABLE credit_note_number_counters (
    financial_year CHAR(9) PRIMARY KEY,
    last_number BIGINT NOT NULL DEFAULT 0 CHECK (last_number >= 0),
    CONSTRAINT chk_credit_note_counter_fy CHECK (
        financial_year ~ '^[0-9]{4}-[0-9]{4}$'
        AND substring(financial_year, 6, 4)::INTEGER =
            substring(financial_year, 1, 4)::INTEGER + 1
    )
);

-- Required referenced keys for invoice-line ownership constraints.
CREATE UNIQUE INDEX uq_invoice_lines_id_invoice
    ON invoice_lines(id, invoice_id);

CREATE TABLE sales_returns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    return_number VARCHAR(40) NOT NULL UNIQUE,
    invoice_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'APPROVED', 'REJECTED')),
    reason VARCHAR(500) NOT NULL,
    return_date DATE NOT NULL,

    subtotal NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (subtotal >= 0),
    discount_total NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (discount_total >= 0),
    taxable_total NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (taxable_total >= 0),
    cgst_total NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (cgst_total >= 0),
    sgst_total NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (sgst_total >= 0),
    igst_total NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (igst_total >= 0),
    grand_total NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (grand_total >= 0),

    created_by UUID NOT NULL REFERENCES app_users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    approved_by UUID REFERENCES app_users(id) ON DELETE RESTRICT,
    approved_at TIMESTAMPTZ,
    rejected_by UUID REFERENCES app_users(id) ON DELETE RESTRICT,
    rejected_at TIMESTAMPTZ,
    rejection_reason VARCHAR(500),

    CONSTRAINT fk_sales_returns_invoice_customer
        FOREIGN KEY (invoice_id, customer_id)
        REFERENCES invoices(id, customer_id) ON DELETE RESTRICT,

    CONSTRAINT uq_sales_returns_id_invoice_customer
        UNIQUE (id, invoice_id, customer_id),

    CONSTRAINT uq_sales_returns_id_invoice
        UNIQUE (id, invoice_id),

    CONSTRAINT chk_sales_returns_status_metadata CHECK (
        (
            status = 'DRAFT'
            AND approved_by IS NULL AND approved_at IS NULL
            AND rejected_by IS NULL AND rejected_at IS NULL
            AND rejection_reason IS NULL
        )
        OR
        (
            status = 'APPROVED'
            AND approved_by IS NOT NULL AND approved_at IS NOT NULL
            AND rejected_by IS NULL AND rejected_at IS NULL
            AND rejection_reason IS NULL
        )
        OR
        (
            status = 'REJECTED'
            AND approved_by IS NULL AND approved_at IS NULL
            AND rejected_by IS NOT NULL AND rejected_at IS NOT NULL
            AND rejection_reason IS NOT NULL
            AND btrim(rejection_reason) <> ''
        )
    )
);

CREATE INDEX idx_sales_returns_invoice
    ON sales_returns(invoice_id, status);

CREATE INDEX idx_sales_returns_customer_date
    ON sales_returns(customer_id, return_date DESC);

CREATE TABLE sales_return_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sales_return_id UUID NOT NULL,
    invoice_id UUID NOT NULL,
    invoice_line_id UUID NOT NULL,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    warehouse_id UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,

    quantity NUMERIC(14,3) NOT NULL CHECK (quantity > 0),
    disposition VARCHAR(16) NOT NULL
        CHECK (disposition IN ('RESTOCK', 'DAMAGED')),

    unit_sale_price NUMERIC(14,2) NOT NULL CHECK (unit_sale_price >= 0),
    discount_amount NUMERIC(14,2) NOT NULL CHECK (discount_amount >= 0),
    taxable_value NUMERIC(14,2) NOT NULL CHECK (taxable_value >= 0),
    gst_rate_snapshot NUMERIC(5,2) NOT NULL CHECK (gst_rate_snapshot >= 0),
    cgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (cgst_amount >= 0),
    sgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (sgst_amount >= 0),
    igst_amount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (igst_amount >= 0),
    line_total NUMERIC(14,2) NOT NULL CHECK (line_total >= 0),
    unit_cost_snapshot NUMERIC(14,4) NOT NULL CHECK (unit_cost_snapshot >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_return_lines_return_invoice
        FOREIGN KEY (sales_return_id, invoice_id)
        REFERENCES sales_returns(id, invoice_id) ON DELETE RESTRICT,

    CONSTRAINT fk_return_lines_invoice_line
        FOREIGN KEY (invoice_line_id, invoice_id)
        REFERENCES invoice_lines(id, invoice_id) ON DELETE RESTRICT
);

CREATE INDEX idx_sales_return_lines_return
    ON sales_return_lines(sales_return_id);

CREATE INDEX idx_sales_return_lines_invoice_line
    ON sales_return_lines(invoice_line_id);

CREATE TABLE credit_notes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    credit_note_number VARCHAR(40) NOT NULL,
    financial_year CHAR(9) NOT NULL,
    sales_return_id UUID NOT NULL UNIQUE,
    invoice_id UUID NOT NULL,
    customer_id UUID NOT NULL,

    -- Credit notes are immutable once issued. No void workflow in V40.
    status VARCHAR(12) NOT NULL DEFAULT 'ISSUED'
        CHECK (status = 'ISSUED'),

    issue_date DATE NOT NULL,

    seller_name_snapshot VARCHAR(160) NOT NULL,
    seller_gstin_snapshot CHAR(15),
    seller_address_snapshot TEXT NOT NULL,
    seller_state_code_snapshot CHAR(2) NOT NULL,

    customer_name_snapshot VARCHAR(160) NOT NULL,
    customer_gstin_snapshot CHAR(15),
    customer_address_snapshot TEXT,
    place_of_supply_state_code CHAR(2) NOT NULL,

    subtotal NUMERIC(14,2) NOT NULL CHECK (subtotal >= 0),
    discount_total NUMERIC(14,2) NOT NULL CHECK (discount_total >= 0),
    taxable_total NUMERIC(14,2) NOT NULL CHECK (taxable_total >= 0),
    cgst_total NUMERIC(14,2) NOT NULL CHECK (cgst_total >= 0),
    sgst_total NUMERIC(14,2) NOT NULL CHECK (sgst_total >= 0),
    igst_total NUMERIC(14,2) NOT NULL CHECK (igst_total >= 0),
    grand_total NUMERIC(14,2) NOT NULL CHECK (grand_total >= 0),

    reason VARCHAR(500) NOT NULL,
    issued_by UUID NOT NULL REFERENCES app_users(id) ON DELETE RESTRICT,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_credit_notes_financial_year_number
        UNIQUE (financial_year, credit_note_number),

    CONSTRAINT fk_credit_notes_return_invoice_customer
        FOREIGN KEY (sales_return_id, invoice_id, customer_id)
        REFERENCES sales_returns(id, invoice_id, customer_id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_credit_notes_invoice_customer
        FOREIGN KEY (invoice_id, customer_id)
        REFERENCES invoices(id, customer_id) ON DELETE RESTRICT,

    CONSTRAINT uq_credit_notes_id_invoice
        UNIQUE (id, invoice_id),

    CONSTRAINT uq_credit_notes_id_customer
        UNIQUE (id, customer_id),

    CONSTRAINT chk_credit_notes_financial_year CHECK (
        financial_year ~ '^[0-9]{4}-[0-9]{4}$'
        AND substring(financial_year, 6, 4)::INTEGER =
            substring(financial_year, 1, 4)::INTEGER + 1
    ),

    CONSTRAINT chk_credit_notes_state_codes CHECK (
        seller_state_code_snapshot ~ '^[0-9]{2}$'
        AND place_of_supply_state_code ~ '^[0-9]{2}$'
    )
);

CREATE INDEX idx_credit_notes_customer_date
    ON credit_notes(customer_id, issue_date DESC);

CREATE INDEX idx_credit_notes_invoice
    ON credit_notes(invoice_id);

CREATE TABLE credit_note_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    credit_note_id UUID NOT NULL,
    invoice_id UUID NOT NULL,
    invoice_line_id UUID NOT NULL,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,

    sku_snapshot VARCHAR(64) NOT NULL,
    product_name_snapshot VARCHAR(180) NOT NULL,
    hsn_code_snapshot VARCHAR(12) NOT NULL,
    uom_code_snapshot VARCHAR(16) NOT NULL,

    quantity NUMERIC(14,3) NOT NULL CHECK (quantity > 0),
    unit_sale_price NUMERIC(14,2) NOT NULL CHECK (unit_sale_price >= 0),
    discount_amount NUMERIC(14,2) NOT NULL CHECK (discount_amount >= 0),
    taxable_value NUMERIC(14,2) NOT NULL CHECK (taxable_value >= 0),
    gst_rate_snapshot NUMERIC(5,2) NOT NULL CHECK (gst_rate_snapshot >= 0),
    cgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (cgst_amount >= 0),
    sgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (sgst_amount >= 0),
    igst_amount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (igst_amount >= 0),
    line_total NUMERIC(14,2) NOT NULL CHECK (line_total >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_credit_note_lines_credit_invoice
        FOREIGN KEY (credit_note_id, invoice_id)
        REFERENCES credit_notes(id, invoice_id) ON DELETE RESTRICT,

    CONSTRAINT fk_credit_note_lines_invoice_line
        FOREIGN KEY (invoice_line_id, invoice_id)
        REFERENCES invoice_lines(id, invoice_id) ON DELETE RESTRICT
);

CREATE INDEX idx_credit_note_lines_credit_note
    ON credit_note_lines(credit_note_id);

-- Applications reduce receivables. Refunds are separate outgoing payments.
CREATE TABLE credit_note_applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    credit_note_id UUID NOT NULL,
    invoice_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    applied_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    applied_by UUID NOT NULL REFERENCES app_users(id) ON DELETE RESTRICT,

    CONSTRAINT fk_credit_application_credit_customer
        FOREIGN KEY (credit_note_id, customer_id)
        REFERENCES credit_notes(id, customer_id) ON DELETE RESTRICT,

    CONSTRAINT fk_credit_application_invoice_customer
        FOREIGN KEY (invoice_id, customer_id)
        REFERENCES invoices(id, customer_id) ON DELETE RESTRICT
);

CREATE INDEX idx_credit_note_applications_invoice
    ON credit_note_applications(invoice_id);

CREATE INDEX idx_credit_note_applications_credit_note
    ON credit_note_applications(credit_note_id);

-- Multiple partial refunds are allowed. Service logic must lock the credit
-- note and enforce cumulative refunds + applications <= credit note value.
ALTER TABLE customer_payments
    ADD COLUMN credit_note_id UUID
        REFERENCES credit_notes(id) ON DELETE RESTRICT;

CREATE INDEX idx_customer_payments_credit_note
    ON customer_payments(credit_note_id)
    WHERE credit_note_id IS NOT NULL;

-- A refund must be linked to a credit note; receipts must not be linked.
ALTER TABLE customer_payments
    ADD CONSTRAINT chk_customer_payment_credit_note_type
    CHECK (
        (payment_type = 'REFUND' AND credit_note_id IS NOT NULL)
        OR
        (payment_type = 'RECEIPT' AND credit_note_id IS NULL)
    ) NOT VALID;
