package com.hardwarestore.erp.salesreturn.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.entity.InvoiceLine;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "credit_note_lines")
public class CreditNoteLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "credit_note_id", nullable = false, updatable = false)
    private CreditNote creditNote;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_line_id", nullable = false, updatable = false)
    private InvoiceLine invoiceLine;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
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

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected CreditNoteLine() {
    }

    public static CreditNoteLine create(
            CreditNote creditNote,
            SalesReturnLine returnLine
    ) {
        InvoiceLine original = returnLine.getInvoiceLine();

        CreditNoteLine line = new CreditNoteLine();
        line.creditNote = creditNote;
        line.invoice = creditNote.getInvoice();
        line.invoiceLine = original;
        line.product = original.getProduct();

        line.skuSnapshot = original.getSkuSnapshot();
        line.productNameSnapshot = original.getProductNameSnapshot();
        line.hsnCodeSnapshot = original.getHsnCodeSnapshot();
        line.uomCodeSnapshot = original.getUomCodeSnapshot();

        line.quantity = returnLine.getQuantity();
        line.unitSalePrice = returnLine.getUnitSalePrice();
        line.discountAmount = returnLine.getDiscountAmount();
        line.taxableValue = returnLine.getTaxableValue();
        line.gstRateSnapshot = returnLine.getGstRateSnapshot();
        line.cgstAmount = returnLine.getCgstAmount();
        line.sgstAmount = returnLine.getSgstAmount();
        line.igstAmount = returnLine.getIgstAmount();
        line.lineTotal = returnLine.getLineTotal();
        return line;
    }

    public UUID getId() { return id; }
    public CreditNote getCreditNote() { return creditNote; }
    public Invoice getInvoice() { return invoice; }
    public InvoiceLine getInvoiceLine() { return invoiceLine; }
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
    public Instant getCreatedAt() { return createdAt; }
}
