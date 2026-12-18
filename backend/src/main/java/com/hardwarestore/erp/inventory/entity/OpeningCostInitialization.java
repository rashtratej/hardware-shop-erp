package com.hardwarestore.erp.inventory.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "opening_cost_initializations",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_opening_cost_warehouse_product",
                columnNames = {"warehouse_id", "product_id"}
        )
)
public class OpeningCostInitialization {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "quantity_on_hand", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantityOnHand;

    @Column(name = "unit_cost", nullable = false, precision = 14, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "total_value", nullable = false, precision = 18, scale = 4)
    private BigDecimal totalValue;

    @Column(name = "notes", nullable = false, length = 500)
    private String notes;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected OpeningCostInitialization() {}

    public static OpeningCostInitialization create(
            Warehouse warehouse,
            Product product,
            BigDecimal quantityOnHand,
            BigDecimal unitCost,
            String notes,
            UUID createdBy
    ) {
        OpeningCostInitialization audit = new OpeningCostInitialization();
        audit.warehouse = warehouse;
        audit.product = product;
        audit.quantityOnHand = quantityOnHand;
        audit.unitCost = unitCost;
        audit.totalValue = quantityOnHand
                .multiply(unitCost)
                .setScale(4, java.math.RoundingMode.HALF_UP);
        audit.notes = notes.trim();
        audit.createdBy = createdBy;
        return audit;
    }

    public UUID getId() { return id; }
    public BigDecimal getQuantityOnHand() { return quantityOnHand; }
    public BigDecimal getUnitCost() { return unitCost; }
    public BigDecimal getTotalValue() { return totalValue; }
    public String getNotes() { return notes; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}