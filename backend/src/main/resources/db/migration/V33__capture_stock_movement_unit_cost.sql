ALTER TABLE stock_movements
    ADD COLUMN unit_cost NUMERIC(14,4);

COMMENT ON COLUMN stock_movements.unit_cost IS
    'Unit inventory cost captured at movement time; NULL when not available.';
