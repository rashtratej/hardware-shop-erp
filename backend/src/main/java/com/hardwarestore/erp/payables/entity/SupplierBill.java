package com.hardwarestore.erp.payables.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.supplier.entity.Supplier;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(
    name = "supplier_bills",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_supplier_bill_invoice_number",
        columnNames = {"supplier_id", "supplier_invoice_number"}
    )
)
public class SupplierBill {

    public enum GstTreatment {
        INTRA_STATE,
        INTER_STATE,
        NOT_APPLICABLE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "supplier_invoice_number", nullable = false, length = 100)
    private String supplierInvoiceNumber;

    @Column(name = "bill_date", nullable = false)
    private LocalDate billDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false, length = 20)
    private String status = "DRAFT";

    @Enumerated(EnumType.STRING)
    @Column(name = "gst_treatment", length = 20)
    private GstTreatment gstTreatment;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "tax_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "grand_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal grandTotal = BigDecimal.ZERO.setScale(2);

    @Column(length = 1000)
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private AppUser createdBy;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false)
    private Instant updatedAt;

    protected SupplierBill() {
    }

    public static SupplierBill create(
            Supplier supplier,
            String supplierInvoiceNumber,
            LocalDate billDate,
            LocalDate dueDate,
            String notes,
            AppUser createdBy) {
        SupplierBill bill = new SupplierBill();
        bill.supplier = supplier;
        bill.supplierInvoiceNumber = supplierInvoiceNumber.trim();
        bill.billDate = billDate;
        bill.dueDate = dueDate;
        bill.notes = notes;
        bill.createdBy = createdBy;
        return bill;
    }

    public void updateTotals(
            BigDecimal subtotal,
            BigDecimal taxTotal,
            BigDecimal grandTotal) {
        requireDraft();
        this.subtotal = subtotal;
        this.taxTotal = taxTotal;
        this.grandTotal = grandTotal;
    }

    public void issue(GstTreatment gstTreatment) {
        requireDraft();
        if (grandTotal == null || grandTotal.signum() <= 0) {
            throw new IllegalStateException("Supplier bill total must be greater than zero");
        }
        if (gstTreatment == null) {
            throw new IllegalArgumentException("GST treatment is required");
        }
        this.gstTreatment = gstTreatment;
        this.status = "ISSUED";
    }

    public void voidBill() {
        if (!"DRAFT".equals(status)) {
            throw new IllegalStateException("Only draft supplier bills can be voided");
        }
        this.status = "VOID";
    }

    private void requireDraft() {
        if (!"DRAFT".equals(status)) {
            throw new IllegalStateException("Supplier bill must be in DRAFT status");
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Supplier getSupplier() { return supplier; }
    public String getSupplierInvoiceNumber() { return supplierInvoiceNumber; }
    public LocalDate getBillDate() { return billDate; }
    public LocalDate getDueDate() { return dueDate; }
    public String getStatus() { return status; }
    public GstTreatment getGstTreatment() { return gstTreatment; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getTaxTotal() { return taxTotal; }
    public BigDecimal getGrandTotal() { return grandTotal; }
    public String getNotes() { return notes; }
    public AppUser getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
