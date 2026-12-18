package com.hardwarestore.erp.salesreturn.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.entity.InvoiceLine;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sales_return_lines")
public class SalesReturnLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sales_return_id", nullable = false, updatable = false)
    private SalesReturn salesReturn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_line_id", nullable = false, updatable = false)
    private InvoiceLine invoiceLine;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false, updatable = false)
    private Warehouse warehouse;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    @Column(nullable = false, length = 16)
    private String disposition;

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

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected SalesReturnLine() {
    }

    public static SalesReturnLine create(
            SalesReturn salesReturn,
            InvoiceLine invoiceLine,
            BigDecimal quantity,
            String disposition,
            BigDecimal discountAmount,
            BigDecimal taxableValue,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal lineTotal
    ) {
        SalesReturnLine line = new SalesReturnLine();
        line.salesReturn = salesReturn;
        line.invoice = invoiceLine.getInvoice();
        line.invoiceLine = invoiceLine;
        line.product = invoiceLine.getProduct();
        line.warehouse = invoiceLine.getWarehouse();
        line.quantity = quantity;
        line.disposition = disposition;
        line.unitSalePrice = invoiceLine.getUnitSalePrice();
        line.discountAmount = discountAmount;
        line.taxableValue = taxableValue;
        line.gstRateSnapshot = invoiceLine.getGstRateSnapshot();
        line.cgstAmount = cgstAmount;
        line.sgstAmount = sgstAmount;
        line.igstAmount = igstAmount;
        line.lineTotal = lineTotal;
        line.unitCostSnapshot = invoiceLine.getUnitCostSnapshot();
        return line;
    }

    public void updateAmounts(
            BigDecimal discountAmount,
            BigDecimal taxableValue,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal lineTotal
    ) {
        if (!"DRAFT".equals(salesReturn.getStatus())) {
            throw new IllegalStateException(
                    "Only draft sales return lines can be recalculated"
            );
        }

        this.discountAmount = discountAmount;
        this.taxableValue = taxableValue;
        this.cgstAmount = cgstAmount;
        this.sgstAmount = sgstAmount;
        this.igstAmount = igstAmount;
        this.lineTotal = lineTotal;
    }

    public UUID getId() { return id; }
    public SalesReturn getSalesReturn() { return salesReturn; }
    public Invoice getInvoice() { return invoice; }
    public InvoiceLine getInvoiceLine() { return invoiceLine; }
    public Product getProduct() { return product; }
    public Warehouse getWarehouse() { return warehouse; }
    public BigDecimal getQuantity() { return quantity; }
    public String getDisposition() { return disposition; }
    public BigDecimal getUnitSalePrice() { return unitSalePrice; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getTaxableValue() { return taxableValue; }
    public BigDecimal getGstRateSnapshot() { return gstRateSnapshot; }
    public BigDecimal getCgstAmount() { return cgstAmount; }
    public BigDecimal getSgstAmount() { return sgstAmount; }
    public BigDecimal getIgstAmount() { return igstAmount; }
    public BigDecimal getLineTotal() { return lineTotal; }
    public BigDecimal getUnitCostSnapshot() { return unitCostSnapshot; }
    public Instant getCreatedAt() { return createdAt; }
}
