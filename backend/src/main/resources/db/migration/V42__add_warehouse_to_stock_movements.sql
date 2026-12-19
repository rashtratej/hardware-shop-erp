-- Associate stock movements with their physical warehouse.
-- Historical movements belong to MAIN because the system previously
-- supported only the MAIN warehouse.

ALTER TABLE stock_movements
    ADD COLUMN warehouse_id UUID;

UPDATE stock_movements sm
SET warehouse_id = w.id
FROM warehouses w
WHERE w.code = 'MAIN'
  AND sm.warehouse_id IS NULL;

ALTER TABLE stock_movements
    ADD CONSTRAINT fk_stock_movements_warehouse
    FOREIGN KEY (warehouse_id)
    REFERENCES warehouses(id)
    ON DELETE RESTRICT;

CREATE INDEX idx_stock_movements_warehouse_product_created
    ON stock_movements (warehouse_id, product_id, created_at DESC);
