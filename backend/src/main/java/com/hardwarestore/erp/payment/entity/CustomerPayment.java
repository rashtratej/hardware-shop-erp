package com.hardwarestore.erp.payment.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_payments")
public class CustomerPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "credit_note_id", updatable = false)
    private CreditNote creditNote;

    @Column(name = "payment_type", nullable = false, length = 12)
    private String paymentType;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "payment_method", nullable = false, length = 20)
    private String paymentMethod;

    @Column(name = "transaction_reference", length = 100)
    private String transactionReference;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(columnDefinition = "text")
    private String note;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recorded_by", nullable = false, updatable = false)
    private AppUser recordedBy;

    @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false)
    private UUID idempotencyKey;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected CustomerPayment() {
    }

    public static CustomerPayment createReceipt(
            Customer customer,
            BigDecimal amount,
            String paymentMethod,
            String transactionReference,
            Instant receivedAt,
            String note,
            AppUser recordedBy,
            UUID idempotencyKey
    ) {
        CustomerPayment payment = new CustomerPayment();
        payment.customer = customer;
        payment.paymentType = "RECEIPT";
        payment.amount = amount;
        payment.paymentMethod = paymentMethod;
        payment.transactionReference = transactionReference;
        payment.receivedAt = receivedAt;
        payment.note = note;
        payment.recordedBy = recordedBy;
        payment.idempotencyKey = idempotencyKey;
        return payment;
    }

    public static CustomerPayment createRefund(
            CreditNote creditNote,
            BigDecimal amount,
            String paymentMethod,
            String transactionReference,
            Instant refundedAt,
            String note,
            AppUser recordedBy,
            UUID idempotencyKey
    ) {
        CustomerPayment payment = new CustomerPayment();
        payment.customer = creditNote.getCustomer();
        payment.creditNote = creditNote;
        payment.paymentType = "REFUND";
        payment.amount = amount;
        payment.paymentMethod = paymentMethod;
        payment.transactionReference = transactionReference;
        payment.receivedAt = refundedAt;
        payment.note = note;
        payment.recordedBy = recordedBy;
        payment.idempotencyKey = idempotencyKey;
        return payment;
    }

    public UUID getId() { return id; }
    public Customer getCustomer() { return customer; }
    public CreditNote getCreditNote() { return creditNote; }
    public String getPaymentType() { return paymentType; }
    public BigDecimal getAmount() { return amount; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getTransactionReference() { return transactionReference; }
    public Instant getReceivedAt() { return receivedAt; }
    public String getNote() { return note; }
    public AppUser getRecordedBy() { return recordedBy; }
    public UUID getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
}