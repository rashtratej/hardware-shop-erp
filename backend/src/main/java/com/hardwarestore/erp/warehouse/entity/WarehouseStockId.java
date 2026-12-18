package com.hardwarestore.erp.warehouse.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class WarehouseStockId implements Serializable {

    @Column(name = "warehouse_id")
    private UUID warehouseId;

    @Column(name = "product_id")
    private UUID productId;

    protected WarehouseStockId() {}

    public WarehouseStockId(UUID warehouseId, UUID productId) {
        this.warehouseId = warehouseId;
        this.productId = productId;
    }

    public UUID getWarehouseId() { return warehouseId; }
    public UUID getProductId() { return productId; }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof WarehouseStockId that)) return false;
        return Objects.equals(warehouseId, that.warehouseId)
                && Objects.equals(productId, that.productId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(warehouseId, productId);
    }
}
