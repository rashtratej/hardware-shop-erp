package com.hardwarestore.erp.salesreturn.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "sales_returns")
public class SalesReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "return_number", nullable = false, length = 40, unique = true)
    private String returnNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @Column(nullable = false, length = 12)
    private String status = "DRAFT";

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "return_date", nullable = false)
    private LocalDate returnDate;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "discount_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal discountTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "taxable_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "cgst_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal cgstTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "sgst_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal sgstTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "igst_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal igstTotal = BigDecimal.ZERO.setScale(2);

    @Column(name = "grand_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal grandTotal = BigDecimal.ZERO.setScale(2);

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

    protected SalesReturn() {
    }

    public static SalesReturn create(
            String returnNumber,
            Invoice invoice,
            String reason,
            LocalDate returnDate,
            AppUser createdBy
    ) {
        SalesReturn salesReturn = new SalesReturn();
        salesReturn.returnNumber = returnNumber;
        salesReturn.invoice = invoice;
        salesReturn.customer = invoice.getCustomer();
        salesReturn.reason = reason.trim();
        salesReturn.returnDate = returnDate;
        salesReturn.createdBy = createdBy;
        return salesReturn;
    }

    public void updateTotals(
            BigDecimal subtotal,
            BigDecimal discountTotal,
            BigDecimal taxableTotal,
            BigDecimal cgstTotal,
            BigDecimal sgstTotal,
            BigDecimal igstTotal,
            BigDecimal grandTotal
    ) {
        requireDraft();
        this.subtotal = subtotal;
        this.discountTotal = discountTotal;
        this.taxableTotal = taxableTotal;
        this.cgstTotal = cgstTotal;
        this.sgstTotal = sgstTotal;
        this.igstTotal = igstTotal;
        this.grandTotal = grandTotal;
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
            throw new IllegalStateException("Only draft sales returns can be changed");
        }
    }

    public UUID getId() { return id; }
    public String getReturnNumber() { return returnNumber; }
    public Invoice getInvoice() { return invoice; }
    public Customer getCustomer() { return customer; }
    public String getStatus() { return status; }
    public String getReason() { return reason; }
    public LocalDate getReturnDate() { return returnDate; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDiscountTotal() { return discountTotal; }
    public BigDecimal getTaxableTotal() { return taxableTotal; }
    public BigDecimal getCgstTotal() { return cgstTotal; }
    public BigDecimal getSgstTotal() { return sgstTotal; }
    public BigDecimal getIgstTotal() { return igstTotal; }
    public BigDecimal getGrandTotal() { return grandTotal; }
    public AppUser getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public AppUser getApprovedBy() { return approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public AppUser getRejectedBy() { return rejectedBy; }
    public Instant getRejectedAt() { return rejectedAt; }
    public String getRejectionReason() { return rejectionReason; }
}
