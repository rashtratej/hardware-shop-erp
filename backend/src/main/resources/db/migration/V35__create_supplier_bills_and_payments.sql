CREATE TABLE supplier_bills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    supplier_id UUID NOT NULL
        REFERENCES suppliers(id) ON DELETE RESTRICT,

    supplier_invoice_number VARCHAR(100) NOT NULL,

    bill_date DATE NOT NULL,
    due_date DATE NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'ISSUED', 'VOID')),

    subtotal NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (subtotal >= 0),

    tax_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (tax_total >= 0),

    grand_total NUMERIC(14,2) NOT NULL DEFAULT 0
        CHECK (grand_total >= 0),

    notes VARCHAR(1000),

    created_by UUID NOT NULL
        REFERENCES app_users(id) ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_supplier_bill_due_date
        CHECK (due_date >= bill_date),

    CONSTRAINT uq_supplier_bill_invoice_number
        UNIQUE (supplier_id, supplier_invoice_number)
);

CREATE INDEX idx_supplier_bills_supplier_date
    ON supplier_bills(supplier_id, bill_date);

CREATE INDEX idx_supplier_bills_status_due_date
    ON supplier_bills(status, due_date);

CREATE TABLE supplier_bill_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    supplier_bill_id UUID NOT NULL
        REFERENCES supplier_bills(id) ON DELETE RESTRICT,

    goods_receipt_item_id UUID NOT NULL
        REFERENCES goods_receipt_items(id) ON DELETE RESTRICT,

    product_id UUID NOT NULL
        REFERENCES products(id) ON DELETE RESTRICT,

    product_name_snapshot VARCHAR(180) NOT NULL,
    sku_snapshot VARCHAR(100) NOT NULL,

    billed_quantity NUMERIC(14,3) NOT NULL
        CHECK (billed_quantity > 0),

    unit_cost NUMERIC(14,2) NOT NULL
        CHECK (unit_cost >= 0),

    gst_rate NUMERIC(5,2) NOT NULL
        CHECK (gst_rate >= 0 AND gst_rate <= 100),

    taxable_amount NUMERIC(14,2) NOT NULL
        CHECK (taxable_amount >= 0),

    tax_amount NUMERIC(14,2) NOT NULL
        CHECK (tax_amount >= 0),

    line_total NUMERIC(14,2) NOT NULL
        CHECK (line_total >= 0),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_supplier_bill_items_bill
    ON supplier_bill_items(supplier_bill_id);

CREATE INDEX idx_supplier_bill_items_receipt_item
    ON supplier_bill_items(goods_receipt_item_id);

CREATE TABLE supplier_bill_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    supplier_bill_id UUID NOT NULL
        REFERENCES supplier_bills(id) ON DELETE RESTRICT,

    amount NUMERIC(14,2) NOT NULL
        CHECK (amount > 0),

    payment_method VARCHAR(20) NOT NULL
        CHECK (payment_method IN
            ('CASH', 'UPI', 'BANK_TRANSFER', 'CARD', 'CHEQUE', 'OTHER')),

    payment_reference VARCHAR(100),

    paid_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    recorded_by UUID NOT NULL
        REFERENCES app_users(id) ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uq_supplier_bill_payment_reference
    ON supplier_bill_payments(
        supplier_bill_id,
        lower(payment_reference)
    )
    WHERE payment_reference IS NOT NULL;

CREATE INDEX idx_supplier_bill_payments_bill_paid
    ON supplier_bill_payments(supplier_bill_id, paid_at);
