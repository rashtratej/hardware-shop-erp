CREATE TABLE sales_orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number VARCHAR(30) NOT NULL UNIQUE,
    customer_id UUID NOT NULL REFERENCES customers(id),
    order_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    subtotal NUMERIC(14,2) NOT NULL DEFAULT 0,
    tax_total NUMERIC(14,2) NOT NULL DEFAULT 0,
    grand_total NUMERIC(14,2) NOT NULL DEFAULT 0,
    notes VARCHAR(1000),
    created_by UUID NOT NULL REFERENCES app_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    confirmed_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    cancellation_reason VARCHAR(500),

    CONSTRAINT chk_sales_order_status
        CHECK (status IN ('DRAFT', 'CONFIRMED', 'INVOICED', 'CANCELLED')),

    CONSTRAINT chk_sales_order_totals
        CHECK (
            subtotal >= 0
            AND tax_total >= 0
            AND grand_total >= 0
        )
);

CREATE TABLE sales_order_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sales_order_id UUID NOT NULL
        REFERENCES sales_orders(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES products(id),
    line_number INTEGER NOT NULL,
    sku_snapshot VARCHAR(255) NOT NULL,
    product_name_snapshot VARCHAR(180) NOT NULL,
    hsn_code_snapshot VARCHAR(12) NOT NULL,
    uom_code_snapshot VARCHAR(16) NOT NULL,
    quantity NUMERIC(14,3) NOT NULL,
    unit_sale_price NUMERIC(14,2) NOT NULL,
    gst_rate NUMERIC(5,2) NOT NULL,
    taxable_value NUMERIC(14,2) NOT NULL,
    tax_amount NUMERIC(14,2) NOT NULL,
    line_total NUMERIC(14,2) NOT NULL,

    CONSTRAINT uq_sales_order_line
        UNIQUE (sales_order_id, line_number),

    CONSTRAINT chk_sales_order_item_values
        CHECK (
            quantity > 0
            AND unit_sale_price >= 0
            AND gst_rate >= 0
            AND taxable_value >= 0
            AND tax_amount >= 0
            AND line_total >= 0
        )
);

CREATE INDEX idx_sales_orders_customer
    ON sales_orders(customer_id);

CREATE INDEX idx_sales_orders_status_date
    ON sales_orders(status, order_date DESC);

CREATE INDEX idx_sales_order_items_product
    ON sales_order_items(product_id);
