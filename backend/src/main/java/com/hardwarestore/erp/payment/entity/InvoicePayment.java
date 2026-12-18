package com.hardwarestore.erp.payment.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.invoice.entity.Invoice;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "invoice_payments")
public class InvoicePayment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "payment_method", nullable = false, length = 20)
    private String paymentMethod;

    @Column(name = "payment_reference", length = 100)
    private String paymentReference;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "received_by", nullable = false)
    private AppUser receivedBy;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected InvoicePayment() {}

    public static InvoicePayment create(
            Invoice invoice, BigDecimal amount, String method,
            String reference, Instant receivedAt, AppUser user) {
        InvoicePayment p = new InvoicePayment();
        p.invoice = invoice;
        p.amount = amount;
        p.paymentMethod = method;
        p.paymentReference = reference;
        p.receivedAt = receivedAt;
        p.receivedBy = user;
        return p;
    }

    public UUID getId() { return id; }
    public Invoice getInvoice() { return invoice; }
    public BigDecimal getAmount() { return amount; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getPaymentReference() { return paymentReference; }
    public Instant getReceivedAt() { return receivedAt; }
    public AppUser getReceivedBy() { return receivedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
