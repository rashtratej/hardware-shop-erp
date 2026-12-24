package com.hardwarestore.erp.payables.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "supplier_credit_refunds")
public class SupplierCreditRefund {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_credit_id", nullable = false)
    private SupplierCredit supplierCredit;

    @Column(name = "supplier_id", nullable = false, updatable = false)
    private UUID supplierId;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "payment_method", nullable = false, length = 20)
    private String paymentMethod;

    @Column(name = "payment_reference", length = 100)
    private String paymentReference;

    @Column(name = "refunded_at", nullable = false)
    private Instant refundedAt;

    @Column(length = 500)
    private String note;

    @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false)
    private UUID idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recorded_by", nullable = false, updatable = false)
    private AppUser recordedBy;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected SupplierCreditRefund() {
    }

    public static SupplierCreditRefund create(
            SupplierCredit supplierCredit,
            BigDecimal amount,
            String paymentMethod,
            String paymentReference,
            Instant refundedAt,
            String note,
            UUID idempotencyKey,
            AppUser recordedBy
    ) {
        if (supplierCredit == null) {
            throw new IllegalArgumentException("Supplier credit is required");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Refund amount must be greater than zero");
        }
        if (paymentMethod == null || !java.util.Set.of(
                "CASH", "UPI", "BANK_TRANSFER", "CARD", "CHEQUE", "OTHER"
        ).contains(paymentMethod)) {
            throw new IllegalArgumentException("Unsupported refund payment method");
        }
        if (refundedAt == null || idempotencyKey == null || recordedBy == null) {
            throw new IllegalArgumentException(
                    "Refund date, idempotency key and recording user are required"
            );
        }

        SupplierCreditRefund refund = new SupplierCreditRefund();
        refund.supplierCredit = supplierCredit;
        refund.supplierId = supplierCredit.getSupplier().getId();
        refund.amount = amount;
        refund.paymentMethod = paymentMethod;
        refund.paymentReference = normalize(paymentReference);
        refund.refundedAt = refundedAt;
        refund.note = normalize(note);
        refund.idempotencyKey = idempotencyKey;
        refund.recordedBy = recordedBy;
        return refund;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public UUID getId() { return id; }
    public SupplierCredit getSupplierCredit() { return supplierCredit; }
    public UUID getSupplierId() { return supplierId; }
    public BigDecimal getAmount() { return amount; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getPaymentReference() { return paymentReference; }
    public Instant getRefundedAt() { return refundedAt; }
    public String getNote() { return note; }
    public UUID getIdempotencyKey() { return idempotencyKey; }
    public AppUser getRecordedBy() { return recordedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
