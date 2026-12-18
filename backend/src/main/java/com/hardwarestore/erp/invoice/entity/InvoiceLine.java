package com.hardwarestore.erp.invoice.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "invoice_lines")
public class InvoiceLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "sku_snapshot", nullable = false, length = 64)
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

    @Column(name = "discount_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "taxable_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableValue;

    @Column(name = "gst_rate_snapshot", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstRateSnapshot;

    @Column(name = "cgst_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal cgstAmount;

    @Column(name = "sgst_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal sgstAmount;

    @Column(name = "igst_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal igstAmount;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal lineTotal;

    @Column(name = "unit_cost_snapshot", nullable = false, precision = 14, scale = 4)
    private BigDecimal unitCostSnapshot;

    protected InvoiceLine() {}

    public static InvoiceLine create(
            Invoice invoice,
            int lineNumber,
            Warehouse warehouse,
            Product product,
            String sku,
            String productName,
            String hsn,
            String uom,
            BigDecimal quantity,
            BigDecimal unitSalePrice,
            BigDecimal discountAmount,
            BigDecimal taxableValue,
            BigDecimal gstRate,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal lineTotal,
            BigDecimal unitCost
    ) {
        InvoiceLine line = new InvoiceLine();
        line.invoice = invoice;
        line.lineNumber = lineNumber;
        line.warehouse = warehouse;
        line.product = product;
        line.skuSnapshot = sku;
        line.productNameSnapshot = productName;
        line.hsnCodeSnapshot = hsn;
        line.uomCodeSnapshot = uom;
        line.quantity = quantity;
        line.unitSalePrice = unitSalePrice;
        line.discountAmount = discountAmount;
        line.taxableValue = taxableValue;
        line.gstRateSnapshot = gstRate;
        line.cgstAmount = cgst;
        line.sgstAmount = sgst;
        line.igstAmount = igst;
        line.lineTotal = lineTotal;
        line.unitCostSnapshot = unitCost;
        return line;
    }

    public UUID getId() { return id; }
    public Invoice getInvoice() { return invoice; }
    public int getLineNumber() { return lineNumber; }
    public Warehouse getWarehouse() { return warehouse; }
    public Product getProduct() { return product; }
    public String getSkuSnapshot() { return skuSnapshot; }
    public String getProductNameSnapshot() { return productNameSnapshot; }
    public String getHsnCodeSnapshot() { return hsnCodeSnapshot; }
    public String getUomCodeSnapshot() { return uomCodeSnapshot; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitSalePrice() { return unitSalePrice; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxableValue() { return taxableValue; }
    public BigDecimal getGstRateSnapshot() { return gstRateSnapshot; }
    public BigDecimal getCgstAmount() { return cgstAmount; }
    public BigDecimal getSgstAmount() { return sgstAmount; }
    public BigDecimal getIgstAmount() { return igstAmount; }
    public BigDecimal getLineTotal() { return lineTotal; }
    public BigDecimal getUnitCostSnapshot() { return unitCostSnapshot; }
}
