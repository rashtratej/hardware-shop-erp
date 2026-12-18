package com.hardwarestore.erp.payment.repository;

import com.hardwarestore.erp.payment.entity.InvoicePayment;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface InvoicePaymentRepository
        extends JpaRepository<InvoicePayment, UUID> {

    @Query("select coalesce(sum(p.amount), 0) from InvoicePayment p " +
           "where p.invoice.id = :invoiceId")
    BigDecimal sumAmountByInvoiceId(@Param("invoiceId") UUID invoiceId);

    List<InvoicePayment> findByInvoiceIdOrderByReceivedAtAsc(UUID invoiceId);

    boolean existsByInvoiceIdAndPaymentReferenceIgnoreCase(
            UUID invoiceId, String paymentReference);
}
