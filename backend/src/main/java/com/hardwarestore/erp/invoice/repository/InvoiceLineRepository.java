package com.hardwarestore.erp.invoice.repository;

import com.hardwarestore.erp.invoice.entity.InvoiceLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InvoiceLineRepository extends JpaRepository<InvoiceLine, UUID> {
    List<InvoiceLine> findByInvoiceIdOrderByLineNumber(UUID invoiceId);

    List<InvoiceLine> findByIdInAndInvoiceId(
            List<UUID> ids,
            UUID invoiceId
    );
}
