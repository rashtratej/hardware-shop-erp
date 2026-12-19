-- Require MAIN so historical records cannot be silently left unallocated.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM warehouses WHERE code = 'MAIN'
    ) THEN
        RAISE EXCEPTION
            'Cannot apply V44: MAIN warehouse does not exist';
    END IF;
END $$;

-- Warehouse-level allocations for goods receipts.
CREATE TABLE goods_receipt_item_warehouse_allocations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    goods_receipt_item_id UUID NOT NULL
        REFERENCES goods_receipt_items(id) ON DELETE RESTRICT,

    warehouse_id UUID NOT NULL
        REFERENCES warehouses(id) ON DELETE RESTRICT,

    allocated_quantity NUMERIC(14,3) NOT NULL
        CHECK (allocated_quantity > 0),

    unit_cost_snapshot NUMERIC(14,4) NOT NULL
        CHECK (unit_cost_snapshot >= 0),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_goods_receipt_item_warehouse
        UNIQUE (goods_receipt_item_id, warehouse_id)
);

-- Preserve historical receipts as MAIN warehouse allocations.
INSERT INTO goods_receipt_item_warehouse_allocations (
    goods_receipt_item_id,
    warehouse_id,
    allocated_quantity,
    unit_cost_snapshot
)
SELECT
    gri.id,
    w.id,
    gri.received_quantity,
    poi.unit_cost
FROM goods_receipt_items gri
JOIN purchase_order_items poi
    ON poi.id = gri.purchase_order_item_id
JOIN warehouses w
    ON w.code = 'MAIN';

CREATE INDEX idx_goods_receipt_allocations_warehouse
    ON goods_receipt_item_warehouse_allocations (warehouse_id);


-- Warehouse-level dispatch allocations for sales-order lines.
CREATE TABLE sales_order_item_dispatch_allocations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    sales_order_item_id UUID NOT NULL
        REFERENCES sales_order_items(id) ON DELETE CASCADE,

    warehouse_id UUID NOT NULL
        REFERENCES warehouses(id) ON DELETE RESTRICT,

    dispatched_quantity NUMERIC(14,3) NOT NULL
        CHECK (dispatched_quantity > 0),

    unit_cost_snapshot NUMERIC(14,4)
        CHECK (unit_cost_snapshot IS NULL OR unit_cost_snapshot >= 0),

    line_cost_snapshot NUMERIC(16,4)
        CHECK (line_cost_snapshot IS NULL OR line_cost_snapshot >= 0),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_sales_order_item_dispatch_warehouse
        UNIQUE (sales_order_item_id, warehouse_id),

    CONSTRAINT chk_sales_dispatch_cost_snapshot
        CHECK (
            (unit_cost_snapshot IS NULL AND line_cost_snapshot IS NULL)
            OR
            (unit_cost_snapshot IS NOT NULL AND line_cost_snapshot IS NOT NULL)
        )
);

-- Preserve existing sales-order quantities and captured costs.
-- Draft orders have null cost snapshots; confirmed orders retain their
-- original unit cost snapshot.
INSERT INTO sales_order_item_dispatch_allocations (
    sales_order_item_id,
    warehouse_id,
    dispatched_quantity,
    unit_cost_snapshot,
    line_cost_snapshot
)
SELECT
    soi.id,
    w.id,
    soi.quantity,
    soi.unit_cost_snapshot,
    CASE
        WHEN soi.unit_cost_snapshot IS NULL THEN NULL
        ELSE ROUND(soi.quantity * soi.unit_cost_snapshot, 4)
    END
FROM sales_order_items soi
JOIN warehouses w
    ON w.code = 'MAIN';

CREATE INDEX idx_sales_dispatch_allocations_warehouse
    ON sales_order_item_dispatch_allocations (warehouse_id);
