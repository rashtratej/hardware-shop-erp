package com.hardwarestore.erp.salesreturn.repository;

import com.hardwarestore.erp.salesreturn.entity.CreditNoteApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface CreditNoteApplicationRepository
        extends JpaRepository<CreditNoteApplication, UUID> {

    @Query("""
            select coalesce(sum(a.amount), 0)
            from CreditNoteApplication a
            where a.creditNote.id = :creditNoteId
            """)
    BigDecimal sumAppliedByCreditNoteId(
            @Param("creditNoteId") UUID creditNoteId
    );

    @Query("""
            select coalesce(sum(a.amount), 0)
            from CreditNoteApplication a
            where a.invoice.id = :invoiceId
            """)
    BigDecimal sumAppliedByInvoiceId(
            @Param("invoiceId") UUID invoiceId
    );

    Optional<CreditNoteApplication> findByIdempotencyKey(UUID idempotencyKey);
}
