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
@Table(name = "supplier_returns")
public class SupplierReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "return_number", nullable = false, length = 40, unique = true)
    private String returnNumber;

    @Column(name = "financial_year", nullable = false, length = 9)
    private String financialYear;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false, updatable = false)
    private Supplier supplier;

    @Column(nullable = false, length = 12)
    private String status = "DRAFT";

    @Column(name = "return_date", nullable = false)
    private LocalDate returnDate;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(length = 1000)
    private String notes;

    @Column(name = "grni_reversal_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal grniReversalTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "inventory_value_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal inventoryValueTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "taxable_credit_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableCreditTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "cgst_credit_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal cgstCreditTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "sgst_credit_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal sgstCreditTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "igst_credit_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal igstCreditTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "credit_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal creditTotal = BigDecimal.ZERO.setScale(2);

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private AppUser createdBy;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private AppUser approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rejected_by")
    private AppUser rejectedBy;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    protected SupplierReturn() {
    }

    public static SupplierReturn create(
            String returnNumber,
            String financialYear,
            Supplier supplier,
            LocalDate returnDate,
            String reason,
            String notes,
            AppUser createdBy
    ) {
        SupplierReturn result = new SupplierReturn();
        result.returnNumber = returnNumber;
        result.financialYear = financialYear;
        result.supplier = supplier;
        result.returnDate = returnDate;
        result.reason = reason.trim();
        result.notes = normalize(notes);
        result.createdBy = createdBy;
        return result;
    }

    public void updateTotals(
            BigDecimal grniReversalTotal,
            BigDecimal inventoryValueTotal,
            BigDecimal taxableCreditTotal,
            BigDecimal cgstCreditTotal,
            BigDecimal sgstCreditTotal,
            BigDecimal igstCreditTotal,
            BigDecimal creditTotal
    ) {
        requireDraft();
        this.grniReversalTotal = grniReversalTotal;
        this.inventoryValueTotal = inventoryValueTotal;
        this.taxableCreditTotal = taxableCreditTotal;
        this.cgstCreditTotal = cgstCreditTotal;
        this.sgstCreditTotal = sgstCreditTotal;
        this.igstCreditTotal = igstCreditTotal;
        this.creditTotal = creditTotal;
    }

    public void approve(AppUser user) {
        requireDraft();
        this.status = "APPROVED";
        this.approvedBy = user;
        this.approvedAt = Instant.now();
    }

    public void reject(AppUser user, String reason) {
        requireDraft();

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Rejection reason is required");
        }

        this.status = "REJECTED";
        this.rejectedBy = user;
        this.rejectedAt = Instant.now();
        this.rejectionReason = reason.trim();
    }

    private void requireDraft() {
        if (!"DRAFT".equals(status)) {
            throw new IllegalStateException(
                    "Only draft supplier returns can be changed");
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public UUID getId() { return id; }
    public String getReturnNumber() { return returnNumber; }
    public String getFinancialYear() { return financialYear; }
    public Supplier getSupplier() { return supplier; }
    public String getStatus() { return status; }
    public LocalDate getReturnDate() { return returnDate; }
    public String getReason() { return reason; }
    public String getNotes() { return notes; }
    public BigDecimal getGrniReversalTotal() { return grniReversalTotal; }
    public BigDecimal getInventoryValueTotal() { return inventoryValueTotal; }
    public BigDecimal getTaxableCreditTotal() { return taxableCreditTotal; }
    public BigDecimal getCgstCreditTotal() { return cgstCreditTotal; }
    public BigDecimal getSgstCreditTotal() { return sgstCreditTotal; }
    public BigDecimal getIgstCreditTotal() { return igstCreditTotal; }
    public BigDecimal getCreditTotal() { return creditTotal; }
    public AppUser getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public AppUser getApprovedBy() { return approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public AppUser getRejectedBy() { return rejectedBy; }
    public Instant getRejectedAt() { return rejectedAt; }
    public String getRejectionReason() { return rejectionReason; }
}
