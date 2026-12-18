package com.hardwarestore.erp.sales.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "sales_order_items")
public class SalesOrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private java.util.UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sales_order_id", nullable = false)
    private SalesOrder salesOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(name = "sku_snapshot", nullable = false)
    private String skuSnapshot;

    @Column(name = "product_name_snapshot", nullable = false, length = 180)
    private String productNameSnapshot;

    @Column(name = "hsn_code_snapshot", nullable = false, length = 12)
    private String hsnCodeSnapshot;

    @Column(name = "uom_code_snapshot", nullable = false, length = 16)
    private String uomCodeSnapshot;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(name = "unit_sale_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal unitSalePrice;

    @Column(name = "gst_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstRate;

    @Column(name = "taxable_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableValue;

    @Column(name = "tax_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxAmount;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal lineTotal;

    @Column(name = "unit_cost_snapshot", precision = 14, scale = 4)
    private BigDecimal unitCostSnapshot;

    protected SalesOrderItem() {
    }

    public static SalesOrderItem create(
            SalesOrder order,
            Product product,
            int lineNumber,
            BigDecimal quantity,
            BigDecimal unitSalePrice,
            BigDecimal gstRate,
            BigDecimal taxableValue,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {
        SalesOrderItem item = new SalesOrderItem();
        item.salesOrder = order;
        item.product = product;
        item.lineNumber = lineNumber;
        item.skuSnapshot = product.getSku();
        item.productNameSnapshot = product.getName();
        item.hsnCodeSnapshot = product.getHsnCode();
        item.uomCodeSnapshot = product.getUom().getCode();
        item.quantity = quantity;
        item.unitSalePrice = unitSalePrice;
        item.gstRate = gstRate;
        item.taxableValue = taxableValue;
        item.taxAmount = taxAmount;
        item.lineTotal = lineTotal;
        return item;
    }

    public java.util.UUID getId() { return id; }
    public SalesOrder getSalesOrder() { return salesOrder; }
    public Product getProduct() { return product; }
    public int getLineNumber() { return lineNumber; }
    public String getSkuSnapshot() { return skuSnapshot; }
    public String getProductNameSnapshot() { return productNameSnapshot; }
    public String getHsnCodeSnapshot() { return hsnCodeSnapshot; }
    public String getUomCodeSnapshot() { return uomCodeSnapshot; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitSalePrice() { return unitSalePrice; }
    public BigDecimal getGstRate() { return gstRate; }
    public BigDecimal getTaxableValue() { return taxableValue; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getLineTotal() { return lineTotal; }
    public BigDecimal getUnitCostSnapshot() { return unitCostSnapshot; }

    public void captureUnitCost(BigDecimal unitCost) {
        if (unitCost == null || unitCost.signum() < 0) {
            throw new IllegalArgumentException("Unit cost must be non-negative");
        }
        this.unitCostSnapshot = unitCost.setScale(
                4, java.math.RoundingMode.HALF_UP
        );
    }
}
