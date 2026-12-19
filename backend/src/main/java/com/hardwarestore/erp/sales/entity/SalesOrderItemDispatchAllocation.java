package com.hardwarestore.erp.sales.entity;

import com.hardwarestore.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "sales_order_item_dispatch_allocations",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_sales_order_item_dispatch_warehouse",
                columnNames = {"sales_order_item_id", "warehouse_id"}
        )
)
public class SalesOrderItemDispatchAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sales_order_item_id", nullable = false)
    private SalesOrderItem salesOrderItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(name = "dispatched_quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal dispatchedQuantity;

    @Column(name = "unit_cost_snapshot", precision = 14, scale = 4)
    private BigDecimal unitCostSnapshot;

    @Column(name = "line_cost_snapshot", precision = 16, scale = 4)
    private BigDecimal lineCostSnapshot;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected SalesOrderItemDispatchAllocation() {
    }

    public static SalesOrderItemDispatchAllocation create(
            SalesOrderItem salesOrderItem,
            Warehouse warehouse,
            BigDecimal dispatchedQuantity
    ) {
        if (dispatchedQuantity == null || dispatchedQuantity.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Dispatched quantity must be greater than zero"
            );
        }

        SalesOrderItemDispatchAllocation allocation =
                new SalesOrderItemDispatchAllocation();

        allocation.salesOrderItem = salesOrderItem;
        allocation.warehouse = warehouse;
        allocation.dispatchedQuantity = dispatchedQuantity.setScale(
                3, RoundingMode.UNNECESSARY
        );

        return allocation;
    }

    public void captureCost(BigDecimal unitCost) {
        if (unitCost == null || unitCost.signum() < 0) {
            throw new IllegalArgumentException(
                    "Unit cost snapshot must be non-negative"
            );
        }

        this.unitCostSnapshot = unitCost.setScale(
                4, RoundingMode.HALF_UP
        );

        this.lineCostSnapshot = dispatchedQuantity
                .multiply(this.unitCostSnapshot)
                .setScale(4, RoundingMode.HALF_UP);
    }

    public UUID getId() { return id; }
    public SalesOrderItem getSalesOrderItem() { return salesOrderItem; }
    public Warehouse getWarehouse() { return warehouse; }
    public BigDecimal getDispatchedQuantity() { return dispatchedQuantity; }
    public BigDecimal getUnitCostSnapshot() { return unitCostSnapshot; }
    public BigDecimal getLineCostSnapshot() { return lineCostSnapshot; }
    public Instant getCreatedAt() { return createdAt; }
}
