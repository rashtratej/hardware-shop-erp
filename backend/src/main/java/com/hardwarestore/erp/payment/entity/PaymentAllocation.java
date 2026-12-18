package com.hardwarestore.erp.payment.entity;

import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "payment_allocations",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_payment_allocations_payment_invoice",
            columnNames = {"payment_id", "invoice_id"}
        )
    }
)
public class PaymentAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private CustomerPayment payment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected PaymentAllocation() {
    }

    public static PaymentAllocation create(
            CustomerPayment payment,
            Invoice invoice,
            Customer customer,
            BigDecimal amount
    ) {
        PaymentAllocation allocation = new PaymentAllocation();
        allocation.payment = payment;
        allocation.invoice = invoice;
        allocation.customer = customer;
        allocation.amount = amount;
        return allocation;
    }

    public UUID getId() { return id; }
    public CustomerPayment getPayment() { return payment; }
    public Invoice getInvoice() { return invoice; }
    public Customer getCustomer() { return customer; }
    public BigDecimal getAmount() { return amount; }
    public Instant getCreatedAt() { return createdAt; }
}
