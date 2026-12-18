CREATE TABLE opening_cost_initializations (
                                              id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                              warehouse_id UUID NOT NULL
                                                  REFERENCES warehouses(id) ON DELETE RESTRICT,

                                              product_id UUID NOT NULL
                                                  REFERENCES products(id) ON DELETE RESTRICT,

                                              quantity_on_hand NUMERIC(14,3) NOT NULL
                                                  CHECK (quantity_on_hand > 0),

                                              unit_cost NUMERIC(14,4) NOT NULL
                                                  CHECK (unit_cost >= 0),

                                              total_value NUMERIC(18,4) NOT NULL
                                                  CHECK (total_value >= 0),

                                              notes VARCHAR(500) NOT NULL,

                                              created_by UUID NOT NULL
                                                  REFERENCES app_users(id) ON DELETE RESTRICT,

                                              created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                              CONSTRAINT uq_opening_cost_warehouse_product
                                                  UNIQUE (warehouse_id, product_id)
);

CREATE FUNCTION prevent_opening_cost_initialization_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION
        'Opening cost initialization audit is immutable.';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_opening_cost_initializations_immutable
    BEFORE UPDATE OR DELETE ON opening_cost_initializations
    FOR EACH ROW
    EXECUTE FUNCTION prevent_opening_cost_initialization_mutation();