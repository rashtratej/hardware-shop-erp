-- V25: Initialize the main warehouse and cut over current inventory.
-- Opening valuation uses the recorded weighted average of received PO costs.
-- Products without received purchase-cost history remain unvalued and must
-- receive an approved opening cost before invoice posting.

ALTER TABLE warehouse_stock
    ADD COLUMN cost_initialized BOOLEAN NOT NULL DEFAULT FALSE;

INSERT INTO warehouses (code, name, address)
VALUES ('MAIN', 'Main Warehouse', NULL)
ON CONFLICT (code) DO NOTHING;

-- Transfer current global inventory into the main warehouse.
-- Do not replay historical movements; inventory_balances already reflects them.
INSERT INTO warehouse_stock (
    warehouse_id,
    product_id,
    quantity_on_hand,
    weighted_avg_cost,
    cost_initialized
)
SELECT
    w.id,
    ib.product_id,
    ib.quantity_on_hand,
    COALESCE(costs.weighted_avg_cost, 0),
    COALESCE(costs.cost_initialized, FALSE)
FROM inventory_balances ib
CROSS JOIN warehouses w
LEFT JOIN (
    SELECT
        product_id,
        SUM(received_quantity * unit_cost)
            / NULLIF(SUM(received_quantity), 0) AS weighted_avg_cost,
        TRUE AS cost_initialized
    FROM purchase_order_items
    WHERE received_quantity > 0
    GROUP BY product_id
) costs ON costs.product_id = ib.product_id
WHERE w.code = 'MAIN'
ON CONFLICT (warehouse_id, product_id) DO NOTHING;
