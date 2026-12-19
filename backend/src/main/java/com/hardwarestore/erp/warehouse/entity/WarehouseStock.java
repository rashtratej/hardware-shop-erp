package com.hardwarestore.erp.warehouse.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(name = "warehouse_stock")
public class WarehouseStock {

    @EmbeddedId
    private WarehouseStockId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("warehouseId")
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("productId")
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "quantity_on_hand", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantityOnHand;

    @Column(name = "weighted_avg_cost", nullable = false, precision = 14, scale = 4)
    private BigDecimal weightedAverageCost;

    @Column(name = "cost_initialized", nullable = false)
    private boolean costInitialized;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected WarehouseStock() {}

    public static WarehouseStock create(
            Warehouse warehouse,
            Product product
    ) {
        WarehouseStock stock = new WarehouseStock();
        stock.id = new WarehouseStockId(
                warehouse.getId(),
                product.getId()
        );
        stock.warehouse = warehouse;
        stock.product = product;
        stock.quantityOnHand = BigDecimal.ZERO.setScale(3);
        stock.weightedAverageCost = BigDecimal.ZERO.setScale(4);
        stock.costInitialized = false;
        stock.touch();
        return stock;
    }

    public void receive(
            BigDecimal quantity,
            BigDecimal incomingUnitCost
    ) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Received quantity must be positive"
            );
        }

        if (incomingUnitCost == null || incomingUnitCost.signum() < 0) {
            throw new IllegalArgumentException(
                    "Incoming unit cost must be provided and non-negative"
            );
        }

        BigDecimal incomingCost = incomingUnitCost.setScale(
                4, RoundingMode.HALF_UP
        );

        BigDecimal newQuantity = quantityOnHand.add(quantity);

        if (quantityOnHand.signum() == 0) {
            // A receipt into an empty warehouse initializes its valuation.
            weightedAverageCost = incomingCost;
            costInitialized = true;
        } else if (costInitialized) {
            BigDecimal existingValue =
                    quantityOnHand.multiply(weightedAverageCost);
            BigDecimal receivedValue =
                    quantity.multiply(incomingCost);

            weightedAverageCost = existingValue
                    .add(receivedValue)
                    .divide(newQuantity, 4, RoundingMode.HALF_UP);
        } else {
            // Existing quantity has unknown cost; do not falsely value it
            // using only the latest receipt price.
            costInitialized = false;
        }

        quantityOnHand = newQuantity.setScale(3, RoundingMode.UNNECESSARY);
        touch();
    }

    public void addUncosted(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Added quantity must be positive"
            );
        }

        quantityOnHand = quantityOnHand
                .add(quantity)
                .setScale(3, RoundingMode.UNNECESSARY);

        // The warehouse now contains stock whose acquisition cost is unknown.
        costInitialized = false;
        touch();
    }

    public BigDecimal issue(BigDecimal quantity) {
        if (!costInitialized) {
            throw new IllegalStateException(
                    "Stock cost is not initialized for this product in the warehouse"
            );
        }

        if (quantity == null || quantity.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Issued quantity must be positive"
            );
        }

        if (quantityOnHand.compareTo(quantity) < 0) {
            throw new IllegalArgumentException(
                    "Insufficient warehouse stock"
            );
        }

        BigDecimal unitCost = weightedAverageCost.setScale(
                4, RoundingMode.HALF_UP
        );

        quantityOnHand = quantityOnHand
                .subtract(quantity)
                .setScale(3, RoundingMode.UNNECESSARY);
        touch();

        return unitCost;
    }


    public void initializeOpeningCost(BigDecimal approvedUnitCost) {
        if (costInitialized) {
            throw new IllegalStateException(
                    "Stock cost has already been initialized"
            );
        }

        if (quantityOnHand == null || quantityOnHand.signum() <= 0) {
            throw new IllegalStateException(
                    "Cannot initialize cost when warehouse stock is zero"
            );
        }

        if (approvedUnitCost == null || approvedUnitCost.signum() < 0) {
            throw new IllegalArgumentException(
                    "Approved unit cost must be non-negative"
            );
        }

        weightedAverageCost = approvedUnitCost.setScale(
                4, RoundingMode.HALF_UP
        );

        costInitialized = true;
        touch();
    }

    private void touch() {
        updatedAt = Instant.now();
    }

    public WarehouseStockId getId() { return id; }
    public Warehouse getWarehouse() { return warehouse; }
    public Product getProduct() { return product; }
    public BigDecimal getQuantityOnHand() { return quantityOnHand; }
    public BigDecimal getWeightedAverageCost() { return weightedAverageCost; }
    public boolean isCostInitialized() { return costInitialized; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
