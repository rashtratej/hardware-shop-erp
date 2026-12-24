package com.hardwarestore.erp.payables.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "supplier_credit_applications")
public class SupplierCreditApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_credit_id", nullable = false)
    private SupplierCredit supplierCredit;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_bill_id", nullable = false)
    private SupplierBill supplierBill;

    @Column(name = "supplier_id", nullable = false, updatable = false)
    private UUID supplierId;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false)
    private UUID idempotencyKey;

    @Generated(event = EventType.INSERT)
    @Column(name = "applied_at", nullable = false, insertable = false, updatable = false)
    private Instant appliedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "applied_by", nullable = false, updatable = false)
    private AppUser appliedBy;

    protected SupplierCreditApplication() {
    }

    public static SupplierCreditApplication create(
            SupplierCredit supplierCredit,
            SupplierBill supplierBill,
            BigDecimal amount,
            UUID idempotencyKey,
            AppUser appliedBy
    ) {
        if (supplierCredit == null || supplierBill == null) {
            throw new IllegalArgumentException("Supplier credit and supplier bill are required");
        }
        if (!supplierCredit.getSupplier().getId()
                .equals(supplierBill.getSupplier().getId())) {
            throw new IllegalArgumentException(
                    "Supplier credit and supplier bill must belong to the same supplier"
            );
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Application amount must be greater than zero");
        }
        if (idempotencyKey == null || appliedBy == null) {
            throw new IllegalArgumentException(
                    "Idempotency key and applying user are required"
            );
        }

        SupplierCreditApplication application = new SupplierCreditApplication();
        application.supplierCredit = supplierCredit;
        application.supplierBill = supplierBill;
        application.supplierId = supplierCredit.getSupplier().getId();
        application.amount = amount;
        application.idempotencyKey = idempotencyKey;
        application.appliedBy = appliedBy;
        return application;
    }

    public UUID getId() { return id; }
    public SupplierCredit getSupplierCredit() { return supplierCredit; }
    public SupplierBill getSupplierBill() { return supplierBill; }
    public UUID getSupplierId() { return supplierId; }
    public BigDecimal getAmount() { return amount; }
    public UUID getIdempotencyKey() { return idempotencyKey; }
    public Instant getAppliedAt() { return appliedAt; }
    public AppUser getAppliedBy() { return appliedBy; }
}
