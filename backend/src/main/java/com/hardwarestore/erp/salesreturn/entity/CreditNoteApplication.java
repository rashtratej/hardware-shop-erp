package com.hardwarestore.erp.salesreturn.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "credit_note_applications")
public class CreditNoteApplication {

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
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "idempotency_key", unique = true, updatable = false)
    private UUID idempotencyKey;

    @Generated(event = EventType.INSERT)
    @Column(name = "applied_at", nullable = false, insertable = false, updatable = false)
    private Instant appliedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "applied_by", nullable = false, updatable = false)
    private AppUser appliedBy;

    protected CreditNoteApplication() {
    }

    public static CreditNoteApplication create(
            CreditNote creditNote,
            Invoice invoice,
            BigDecimal amount,
            AppUser appliedBy
    ) {
        return create(creditNote, invoice, amount, appliedBy, null);
    }

    public static CreditNoteApplication create(
            CreditNote creditNote,
            Invoice invoice,
            BigDecimal amount,
            AppUser appliedBy,
            UUID idempotencyKey
    ) {
        CreditNoteApplication application = new CreditNoteApplication();
        application.creditNote = creditNote;
        application.invoice = invoice;
        application.customer = creditNote.getCustomer();
        application.amount = amount;
        application.appliedBy = appliedBy;
        application.idempotencyKey = idempotencyKey;
        return application;
    }

    public UUID getId() { return id; }
    public CreditNote getCreditNote() { return creditNote; }
    public Invoice getInvoice() { return invoice; }
    public Customer getCustomer() { return customer; }
    public BigDecimal getAmount() { return amount; }
    public Instant getAppliedAt() { return appliedAt; }
    public AppUser getAppliedBy() { return appliedBy; }
    public UUID getIdempotencyKey() { return idempotencyKey; }
}
