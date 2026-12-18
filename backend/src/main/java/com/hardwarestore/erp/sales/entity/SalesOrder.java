package com.hardwarestore.erp.sales.entity;

import com.hardwarestore.erp.customer.entity.Customer;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "sales_orders")
public class SalesOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_number", nullable = false, unique = true, length = 30)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SalesOrderStatus status;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "tax_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxTotal;

    @Column(name = "grand_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal grandTotal;

    @Column(length = 1000)
    private String notes;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    private void updateTimestamp() {
        this.updatedAt = Instant.now();
    }

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    protected SalesOrder() {
    }

    public static SalesOrder create(
            String orderNumber,
            Customer customer,
            LocalDate orderDate,
            String notes,
            UUID createdBy
    ) {
        SalesOrder order = new SalesOrder();
        order.orderNumber = orderNumber;
        order.customer = customer;
        order.orderDate = orderDate;
        order.notes = notes;
        order.createdBy = createdBy;
        order.status = SalesOrderStatus.DRAFT;
        order.subtotal = BigDecimal.ZERO.setScale(2);
        order.taxTotal = BigDecimal.ZERO.setScale(2);
        order.grandTotal = BigDecimal.ZERO.setScale(2);
        return order;
    }

    public void updateDraft(
            Customer customer,
            LocalDate orderDate,
            String notes
    ) {
        requireDraft();
        this.customer = customer;
        this.orderDate = orderDate;
        this.notes = notes;
    }

    public void updateTotals(
            BigDecimal subtotal,
            BigDecimal taxTotal,
            BigDecimal grandTotal
    ) {
        requireDraft();
        this.subtotal = subtotal;
        this.taxTotal = taxTotal;
        this.grandTotal = grandTotal;
    }

    public void confirm() {
        requireDraft();
        this.status = SalesOrderStatus.CONFIRMED;
        this.confirmedAt = Instant.now();
    }

    public void markInvoiced() {
        if (status != SalesOrderStatus.CONFIRMED) {
            throw new IllegalStateException(
                    "Only confirmed sales orders can be invoiced"
            );
        }
        this.status = SalesOrderStatus.INVOICED;
    }

    public void cancel(String reason) {
        requireDraft();
        this.status = SalesOrderStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancellationReason = reason;
    }

    private void requireDraft() {
        if (status != SalesOrderStatus.DRAFT) {
            throw new IllegalStateException(
                    "Only draft sales orders can be changed"
            );
        }
    }

    public UUID getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public Customer getCustomer() { return customer; }
    public LocalDate getOrderDate() { return orderDate; }
    public SalesOrderStatus getStatus() { return status; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getTaxTotal() { return taxTotal; }
    public BigDecimal getGrandTotal() { return grandTotal; }
    public String getNotes() { return notes; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
}
