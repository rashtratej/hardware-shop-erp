package com.hardwarestore.erp.warehouse.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "stock_transfer_lines")
public class StockTransferLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transfer_id", nullable = false)
    private StockTransfer transfer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "quantity", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(
            name = "unit_cost_snapshot",
            nullable = false,
            precision = 14,
            scale = 4
    )
    private BigDecimal unitCostSnapshot;

    protected StockTransferLine() {}

    public static StockTransferLine create(
            StockTransfer transfer,
            Product product,
            BigDecimal quantity,
            BigDecimal unitCostSnapshot
    ) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Transfer quantity must be positive"
            );
        }

        if (unitCostSnapshot == null || unitCostSnapshot.signum() < 0) {
            throw new IllegalArgumentException(
                    "Transfer unit cost must be non-negative"
            );
        }

        StockTransferLine line = new StockTransferLine();
        line.transfer = transfer;
        line.product = product;
        line.quantity = quantity;
        line.unitCostSnapshot = unitCostSnapshot;
        return line;
    }

    public void captureUnitCostSnapshot(BigDecimal unitCostSnapshot) {
        if (!"DRAFT".equals(transfer.getStatus())) {
            throw new IllegalStateException(
                    "Cost snapshots can only be updated on draft transfers"
            );
        }
        if (unitCostSnapshot == null || unitCostSnapshot.signum() < 0) {
            throw new IllegalArgumentException(
                    "Transfer unit cost must be non-negative"
            );
        }
        this.unitCostSnapshot = unitCostSnapshot.setScale(
                4,
                java.math.RoundingMode.HALF_UP
        );
    }

    public UUID getId() { return id; }
    public StockTransfer getTransfer() { return transfer; }
    public Product getProduct() { return product; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitCostSnapshot() { return unitCostSnapshot; }
}
