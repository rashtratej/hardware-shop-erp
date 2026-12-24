package com.hardwarestore.erp.payables.entity;

import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "supplier_return_lines")
public class SupplierReturnLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_return_id", nullable = false, updatable = false)
    private SupplierReturn supplierReturn;

    @Column(name = "supplier_id", nullable = false, updatable = false)
    private UUID supplierId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goods_receipt_item_id", nullable = false, updatable = false)
    private GoodsReceiptItem goodsReceiptItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_bill_item_id", updatable = false)
    private SupplierBillItem supplierBillItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false, updatable = false)
    private Warehouse warehouse;

    @Column(name = "product_name_snapshot", nullable = false, length = 180)
    private String productNameSnapshot;

    @Column(name = "sku_snapshot", nullable = false, length = 100)
    private String skuSnapshot;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "baseline_unit_cost", nullable = false, precision = 14, scale = 4)
    private BigDecimal baselineUnitCost;

    @Column(name = "grni_reversal_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal grniReversalAmount = BigDecimal.ZERO.setScale(2);

    @Column(name = "billed_unit_cost", nullable = false, precision = 14, scale = 2)
    private BigDecimal billedUnitCost = BigDecimal.ZERO.setScale(2);

    @Column(name = "gst_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstRate = BigDecimal.ZERO.setScale(2);

    @Column(name = "taxable_credit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableCreditAmount = BigDecimal.ZERO.setScale(2);

    @Column(name = "cgst_credit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal cgstCreditAmount = BigDecimal.ZERO.setScale(2);

    @Column(name = "sgst_credit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal sgstCreditAmount = BigDecimal.ZERO.setScale(2);

    @Column(name = "igst_credit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal igstCreditAmount = BigDecimal.ZERO.setScale(2);

    @Column(name = "supplier_credit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal supplierCreditAmount = BigDecimal.ZERO.setScale(2);

    @Column(name = "inventory_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal inventoryValue = BigDecimal.ZERO.setScale(2);

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected SupplierReturnLine() {
    }

    public static SupplierReturnLine create(
            SupplierReturn supplierReturn,
            GoodsReceiptItem goodsReceiptItem,
            SupplierBillItem supplierBillItem,
            Warehouse warehouse,
            BigDecimal quantity,
            BigDecimal baselineUnitCost
    ) {
        SupplierReturnLine line = new SupplierReturnLine();
        line.supplierReturn = supplierReturn;
        line.supplierId = supplierReturn.getSupplier().getId();
        line.goodsReceiptItem = goodsReceiptItem;
        line.supplierBillItem = supplierBillItem;
        line.product = goodsReceiptItem.getProduct();
        line.warehouse = warehouse;
        line.productNameSnapshot = goodsReceiptItem.getProduct().getName();
        line.skuSnapshot = goodsReceiptItem.getProduct().getSku();
        line.quantity = quantity;
        line.baselineUnitCost = baselineUnitCost;
        return line;
    }

    public void setUnbilledAmounts(
            BigDecimal grniReversalAmount,
            BigDecimal inventoryValue
    ) {
        requireDraft();

        if (supplierBillItem != null) {
            throw new IllegalStateException(
                    "Unbilled amounts cannot be set on a billed return line");
        }

        this.grniReversalAmount = grniReversalAmount;
        this.inventoryValue = inventoryValue;
    }

    public void setBilledAmounts(
            BigDecimal billedUnitCost,
            BigDecimal gstRate,
            BigDecimal taxableCreditAmount,
            BigDecimal cgstCreditAmount,
            BigDecimal sgstCreditAmount,
            BigDecimal igstCreditAmount,
            BigDecimal supplierCreditAmount,
            BigDecimal inventoryValue
    ) {
        requireDraft();

        if (supplierBillItem == null) {
            throw new IllegalStateException(
                    "Billed amounts require a supplier bill item");
        }

        this.billedUnitCost = billedUnitCost;
        this.gstRate = gstRate;
        this.taxableCreditAmount = taxableCreditAmount;
        this.cgstCreditAmount = cgstCreditAmount;
        this.sgstCreditAmount = sgstCreditAmount;
        this.igstCreditAmount = igstCreditAmount;
        this.supplierCreditAmount = supplierCreditAmount;
        this.inventoryValue = inventoryValue;
    }

    private void requireDraft() {
        if (!"DRAFT".equals(supplierReturn.getStatus())) {
            throw new IllegalStateException(
                    "Only draft supplier return lines can be changed");
        }
    }

    public UUID getId() { return id; }
    public SupplierReturn getSupplierReturn() { return supplierReturn; }
    public UUID getSupplierId() { return supplierId; }
    public GoodsReceiptItem getGoodsReceiptItem() { return goodsReceiptItem; }
    public SupplierBillItem getSupplierBillItem() { return supplierBillItem; }
    public Product getProduct() { return product; }
    public Warehouse getWarehouse() { return warehouse; }
    public String getProductNameSnapshot() { return productNameSnapshot; }
    public String getSkuSnapshot() { return skuSnapshot; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getBaselineUnitCost() { return baselineUnitCost; }
    public BigDecimal getGrniReversalAmount() { return grniReversalAmount; }
    public BigDecimal getBilledUnitCost() { return billedUnitCost; }
    public BigDecimal getGstRate() { return gstRate; }
    public BigDecimal getTaxableCreditAmount() { return taxableCreditAmount; }
    public BigDecimal getCgstCreditAmount() { return cgstCreditAmount; }
    public BigDecimal getSgstCreditAmount() { return sgstCreditAmount; }
    public BigDecimal getIgstCreditAmount() { return igstCreditAmount; }
    public BigDecimal getSupplierCreditAmount() { return supplierCreditAmount; }
    public BigDecimal getInventoryValue() { return inventoryValue; }
    public Instant getCreatedAt() { return createdAt; }
}
