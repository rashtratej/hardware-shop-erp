package com.hardwarestore.erp.purchase.entity;

import com.hardwarestore.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "goods_receipt_item_warehouse_allocations",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_goods_receipt_item_warehouse",
                columnNames = {"goods_receipt_item_id", "warehouse_id"}
        )
)
public class GoodsReceiptItemWarehouseAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goods_receipt_item_id", nullable = false)
    private GoodsReceiptItem goodsReceiptItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(name = "allocated_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal allocatedQuantity;

    @Column(name = "unit_cost_snapshot", nullable = false, precision = 14, scale = 4)
    private BigDecimal unitCostSnapshot;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected GoodsReceiptItemWarehouseAllocation() {
    }

    public static GoodsReceiptItemWarehouseAllocation create(
            GoodsReceiptItem goodsReceiptItem,
            Warehouse warehouse,
            BigDecimal allocatedQuantity,
            BigDecimal unitCostSnapshot
    ) {
        if (allocatedQuantity == null || allocatedQuantity.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Allocated quantity must be greater than zero"
            );
        }
        if (unitCostSnapshot == null || unitCostSnapshot.signum() < 0) {
            throw new IllegalArgumentException(
                    "Unit cost snapshot must be non-negative"
            );
        }

        GoodsReceiptItemWarehouseAllocation allocation =
                new GoodsReceiptItemWarehouseAllocation();

        allocation.goodsReceiptItem = goodsReceiptItem;
        allocation.warehouse = warehouse;
        allocation.allocatedQuantity = allocatedQuantity.setScale(
                3, RoundingMode.UNNECESSARY
        );
        allocation.unitCostSnapshot = unitCostSnapshot.setScale(
                4, RoundingMode.HALF_UP
        );

        return allocation;
    }

    public UUID getId() { return id; }
    public GoodsReceiptItem getGoodsReceiptItem() { return goodsReceiptItem; }
    public Warehouse getWarehouse() { return warehouse; }
    public BigDecimal getAllocatedQuantity() { return allocatedQuantity; }
    public BigDecimal getUnitCostSnapshot() { return unitCostSnapshot; }
    public Instant getCreatedAt() { return createdAt; }
}
