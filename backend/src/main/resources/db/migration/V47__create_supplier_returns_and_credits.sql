-- V47: Supplier returns, supplier credits, applications and refunds.
-- Original goods receipts, supplier bills and payments remain immutable.

CREATE TABLE supplier_return_number_counters (
    financial_year CHAR(9) PRIMARY KEY,
    last_number BIGINT NOT NULL DEFAULT 0 CHECK (last_number >= 0),
    CONSTRAINT chk_supplier_return_counter_fy CHECK (
        financial_year ~ '^[0-9]{4}-[0-9]{4}$'
        AND substring(financial_year, 6, 4)::INTEGER =
            substring(financial_year, 1, 4)::INTEGER + 1
    )
);

CREATE TABLE supplier_credit_number_counters (
    financial_year CHAR(9) PRIMARY KEY,
    last_number BIGINT NOT NULL DEFAULT 0 CHECK (last_number >= 0),
    CONSTRAINT chk_supplier_credit_counter_fy CHECK (
        financial_year ~ '^[0-9]{4}-[0-9]{4}$'
        AND substring(financial_year, 6, 4)::INTEGER =
            substring(financial_year, 1, 4)::INTEGER + 1
    )
);

-- Composite keys ensure supplier ownership is enforced by the database.
CREATE UNIQUE INDEX uq_supplier_bills_id_supplier
    ON supplier_bills(id, supplier_id);

CREATE UNIQUE INDEX uq_supplier_bill_items_id_receipt_item
    ON supplier_bill_items(id, goods_receipt_item_id);

CREATE TABLE supplier_returns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    return_number VARCHAR(40) NOT NULL UNIQUE,
    financial_year CHAR(9) NOT NULL,

    supplier_id UUID NOT NULL
        REFERENCES suppliers(id) ON DELETE RESTRICT,

    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'APPROVED', 'REJECTED')),

    return_date DATE NOT NULL,
    reason VARCHAR(500) NOT NULL,
    notes VARCHAR(1000),

    grni_reversal_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (grni_reversal_total >= 0),

    inventory_value_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (inventory_value_total >= 0),

    taxable_credit_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (taxable_credit_total >= 0),

    cgst_credit_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (cgst_credit_total >= 0),

    sgst_credit_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (sgst_credit_total >= 0),

    igst_credit_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (igst_credit_total >= 0),

    credit_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (credit_total >= 0),

    created_by UUID NOT NULL
        REFERENCES app_users(id) ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    approved_by UUID REFERENCES app_users(id) ON DELETE RESTRICT,
    approved_at TIMESTAMPTZ,

    rejected_by UUID REFERENCES app_users(id) ON DELETE RESTRICT,
    rejected_at TIMESTAMPTZ,
    rejection_reason VARCHAR(500),

    CONSTRAINT uq_supplier_returns_id_supplier
        UNIQUE (id, supplier_id),

    CONSTRAINT chk_supplier_returns_financial_year CHECK (
        financial_year ~ '^[0-9]{4}-[0-9]{4}$'
        AND substring(financial_year, 6, 4)::INTEGER =
            substring(financial_year, 1, 4)::INTEGER + 1
    ),

    CONSTRAINT chk_supplier_returns_status_metadata CHECK (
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

CREATE INDEX idx_supplier_returns_supplier_date
    ON supplier_returns(supplier_id, return_date DESC);

CREATE INDEX idx_supplier_returns_status_date
    ON supplier_returns(status, return_date DESC);

CREATE TABLE supplier_return_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    supplier_return_id UUID NOT NULL,
    supplier_id UUID NOT NULL,

    goods_receipt_item_id UUID NOT NULL
        REFERENCES goods_receipt_items(id) ON DELETE RESTRICT,

    supplier_bill_item_id UUID,

    product_id UUID NOT NULL
        REFERENCES products(id) ON DELETE RESTRICT,

    warehouse_id UUID NOT NULL
        REFERENCES warehouses(id) ON DELETE RESTRICT,

    product_name_snapshot VARCHAR(180) NOT NULL,
    sku_snapshot VARCHAR(100) NOT NULL,

    quantity NUMERIC(14,3) NOT NULL CHECK (quantity > 0),

    -- Original PO baseline used for unbilled GRNI reversal.
    baseline_unit_cost NUMERIC(14,4) NOT NULL
        CHECK (baseline_unit_cost >= 0),

    grni_reversal_amount NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (grni_reversal_amount >= 0),

    -- Original supplier bill values. Zero for unbilled returns.
    billed_unit_cost NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (billed_unit_cost >= 0),

    gst_rate NUMERIC(5,2) NOT NULL DEFAULT 0
        CHECK (gst_rate >= 0 AND gst_rate <= 100),

    taxable_credit_amount NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (taxable_credit_amount >= 0),

    cgst_credit_amount NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (cgst_credit_amount >= 0),

    sgst_credit_amount NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (sgst_credit_amount >= 0),

    igst_credit_amount NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (igst_credit_amount >= 0),

    supplier_credit_amount NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (supplier_credit_amount >= 0),

    -- Actual weighted-average warehouse carrying value removed at approval.
    inventory_value NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (inventory_value >= 0),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_supplier_return_lines_return_supplier
        FOREIGN KEY (supplier_return_id, supplier_id)
        REFERENCES supplier_returns(id, supplier_id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_supplier_return_lines_bill_receipt
        FOREIGN KEY (supplier_bill_item_id, goods_receipt_item_id)
        REFERENCES supplier_bill_items(id, goods_receipt_item_id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_supplier_return_line_billing CHECK (
        (
            supplier_bill_item_id IS NULL
            AND billed_unit_cost = 0
            AND gst_rate = 0
            AND taxable_credit_amount = 0
            AND cgst_credit_amount = 0
            AND sgst_credit_amount = 0
            AND igst_credit_amount = 0
            AND supplier_credit_amount = 0
        )
        OR
        (
            supplier_bill_item_id IS NOT NULL
            AND supplier_credit_amount =
                taxable_credit_amount
                + cgst_credit_amount
                + sgst_credit_amount
                + igst_credit_amount
        )
    )
);

CREATE INDEX idx_supplier_return_lines_return
    ON supplier_return_lines(supplier_return_id);

CREATE INDEX idx_supplier_return_lines_receipt_item
    ON supplier_return_lines(goods_receipt_item_id);

CREATE INDEX idx_supplier_return_lines_bill_item
    ON supplier_return_lines(supplier_bill_item_id)
    WHERE supplier_bill_item_id IS NOT NULL;

CREATE INDEX idx_supplier_return_lines_product_warehouse
    ON supplier_return_lines(product_id, warehouse_id);

-- One supplier credit document is created for each approved supplier return.
CREATE TABLE supplier_credits (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    credit_number VARCHAR(40) NOT NULL,
    financial_year CHAR(9) NOT NULL,

    supplier_return_id UUID NOT NULL UNIQUE,
    supplier_id UUID NOT NULL,

    supplier_credit_note_number VARCHAR(100),

    status VARCHAR(12) NOT NULL DEFAULT 'ISSUED'
        CHECK (status = 'ISSUED'),

    issue_date DATE NOT NULL,

    taxable_total NUMERIC(14,2) NOT NULL CHECK (taxable_total >= 0),
    cgst_total NUMERIC(14,2) NOT NULL CHECK (cgst_total >= 0),
    sgst_total NUMERIC(14,2) NOT NULL CHECK (sgst_total >= 0),
    igst_total NUMERIC(14,2) NOT NULL CHECK (igst_total >= 0),
    grand_total NUMERIC(14,2) NOT NULL CHECK (grand_total >= 0),

    issued_by UUID NOT NULL
        REFERENCES app_users(id) ON DELETE RESTRICT,

    issued_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_supplier_credits_financial_year_number
        UNIQUE (financial_year, credit_number),

    CONSTRAINT uq_supplier_credits_id_supplier
        UNIQUE (id, supplier_id),

    CONSTRAINT fk_supplier_credits_return_supplier
        FOREIGN KEY (supplier_return_id, supplier_id)
        REFERENCES supplier_returns(id, supplier_id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_supplier_credits_financial_year CHECK (
        financial_year ~ '^[0-9]{4}-[0-9]{4}$'
        AND substring(financial_year, 6, 4)::INTEGER =
            substring(financial_year, 1, 4)::INTEGER + 1
    ),

    CONSTRAINT chk_supplier_credit_total CHECK (
        grand_total = taxable_total + cgst_total + sgst_total + igst_total
    )
);

CREATE INDEX idx_supplier_credits_supplier_date
    ON supplier_credits(supplier_id, issue_date DESC);

-- Credit applications reduce the payable balance on another bill
-- belonging to the same supplier.
CREATE TABLE supplier_credit_applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    supplier_credit_id UUID NOT NULL,
    supplier_bill_id UUID NOT NULL,
    supplier_id UUID NOT NULL,

    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),

    idempotency_key UUID NOT NULL UNIQUE,

    applied_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    applied_by UUID NOT NULL
        REFERENCES app_users(id) ON DELETE RESTRICT,

    CONSTRAINT fk_supplier_credit_application_credit_supplier
        FOREIGN KEY (supplier_credit_id, supplier_id)
        REFERENCES supplier_credits(id, supplier_id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_supplier_credit_application_bill_supplier
        FOREIGN KEY (supplier_bill_id, supplier_id)
        REFERENCES supplier_bills(id, supplier_id)
        ON DELETE RESTRICT
);

CREATE INDEX idx_supplier_credit_applications_credit
    ON supplier_credit_applications(supplier_credit_id);

CREATE INDEX idx_supplier_credit_applications_bill
    ON supplier_credit_applications(supplier_bill_id);

-- Refunds are money actually received from the supplier.
-- They are never represented as negative supplier bill payments.
CREATE TABLE supplier_credit_refunds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    supplier_credit_id UUID NOT NULL,
    supplier_id UUID NOT NULL,

    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),

    payment_method VARCHAR(20) NOT NULL
        CHECK (payment_method IN (
            'CASH', 'UPI', 'BANK_TRANSFER', 'CARD', 'CHEQUE', 'OTHER'
        )),

    payment_reference VARCHAR(100),

    refunded_at TIMESTAMPTZ NOT NULL,

    note VARCHAR(500),

    idempotency_key UUID NOT NULL UNIQUE,

    recorded_by UUID NOT NULL
        REFERENCES app_users(id) ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_supplier_credit_refund_credit_supplier
        FOREIGN KEY (supplier_credit_id, supplier_id)
        REFERENCES supplier_credits(id, supplier_id)
        ON DELETE RESTRICT
);

CREATE INDEX idx_supplier_credit_refunds_credit
    ON supplier_credit_refunds(supplier_credit_id, refunded_at DESC);

CREATE UNIQUE INDEX uq_supplier_credit_refund_reference
    ON supplier_credit_refunds(
        supplier_credit_id,
        lower(payment_reference)
    )
    WHERE payment_reference IS NOT NULL;
