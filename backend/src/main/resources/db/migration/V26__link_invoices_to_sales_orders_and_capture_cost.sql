-- Capture inventory cost at sales-order confirmation.
ALTER TABLE sales_order_items
    ADD COLUMN unit_cost_snapshot NUMERIC(14,4);

-- Link an invoice to the sales order it invoices.
ALTER TABLE invoices
    ADD COLUMN sales_order_id UUID
        REFERENCES sales_orders(id) ON DELETE RESTRICT;

-- One invoice per sales order; NULL remains available for standalone invoices.
CREATE UNIQUE INDEX uq_invoices_sales_order_id
    ON invoices(sales_order_id)
    WHERE sales_order_id IS NOT NULL;
