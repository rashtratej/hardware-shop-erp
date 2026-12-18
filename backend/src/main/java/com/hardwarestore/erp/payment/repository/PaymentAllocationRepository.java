package com.hardwarestore.erp.payment.repository;

import com.hardwarestore.erp.payment.entity.PaymentAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PaymentAllocationRepository
        extends JpaRepository<PaymentAllocation, UUID> {

    @Query("""
            select coalesce(sum(a.amount), 0)
            from PaymentAllocation a
            where a.payment.id = :paymentId
            """)
    BigDecimal sumAllocatedByPaymentId(
            @Param("paymentId") UUID paymentId);

    @Query("""
            select coalesce(sum(a.amount), 0)
            from PaymentAllocation a
            where a.invoice.id = :invoiceId
            """)
    BigDecimal sumAllocatedByInvoiceId(
            @Param("invoiceId") UUID invoiceId);

    List<PaymentAllocation> findByPaymentIdOrderByCreatedAtAsc(
            UUID paymentId);

    List<PaymentAllocation> findByInvoiceId(UUID invoiceId);

    boolean existsByPaymentIdAndInvoiceId(UUID paymentId, UUID invoiceId);
}
