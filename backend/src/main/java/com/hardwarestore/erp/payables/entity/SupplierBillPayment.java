package com.hardwarestore.erp.payables.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "supplier_bill_payments")
public class SupplierBillPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_bill_id", nullable = false)
    private SupplierBill supplierBill;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "payment_method", nullable = false, length = 20)
    private String paymentMethod;

    @Column(name = "payment_reference", length = 100)
    private String paymentReference;

    @Column(name = "paid_at", nullable = false)
    private Instant paidAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recorded_by", nullable = false, updatable = false)
    private AppUser recordedBy;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected SupplierBillPayment() {
    }

    public static SupplierBillPayment create(
            SupplierBill bill,
            BigDecimal amount,
            String paymentMethod,
            String paymentReference,
            Instant paidAt,
            AppUser recordedBy) {
        SupplierBillPayment payment = new SupplierBillPayment();
        payment.supplierBill = bill;
        payment.amount = amount;
        payment.paymentMethod = paymentMethod;
        payment.paymentReference = paymentReference;
        payment.paidAt = paidAt;
        payment.recordedBy = recordedBy;
        return payment;
    }

    public UUID getId() { return id; }
    public SupplierBill getSupplierBill() { return supplierBill; }
    public BigDecimal getAmount() { return amount; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getPaymentReference() { return paymentReference; }
    public Instant getPaidAt() { return paidAt; }
    public AppUser getRecordedBy() { return recordedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
