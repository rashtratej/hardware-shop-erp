package com.hardwarestore.erp.salesreturn.repository;

import com.hardwarestore.erp.salesreturn.entity.SalesReturnLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface SalesReturnLineRepository
        extends JpaRepository<SalesReturnLine, UUID> {

    List<SalesReturnLine> findBySalesReturnIdOrderByCreatedAtAsc(UUID salesReturnId);

    @Query("""
            select coalesce(sum(line.quantity), 0)
            from SalesReturnLine line
            where line.invoiceLine.id = :invoiceLineId
              and line.salesReturn.status = 'APPROVED'
            """)
    BigDecimal sumApprovedQuantityByInvoiceLineId(
            @Param("invoiceLineId") UUID invoiceLineId
    );

    @Query("""
            select coalesce(sum(line.quantity), 0)
            from SalesReturnLine line
            where line.salesReturn.id = :salesReturnId
            """)
    BigDecimal sumQuantityBySalesReturnId(
            @Param("salesReturnId") UUID salesReturnId
    );
}
