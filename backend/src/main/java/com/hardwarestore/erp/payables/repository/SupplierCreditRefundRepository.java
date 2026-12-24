package com.hardwarestore.erp.payables.repository;

import com.hardwarestore.erp.payables.entity.SupplierCreditRefund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupplierCreditRefundRepository
        extends JpaRepository<SupplierCreditRefund, UUID> {

    @Query("""
            select coalesce(sum(r.amount), 0)
            from SupplierCreditRefund r
            where r.supplierCredit.id = :creditId
            """)
    BigDecimal sumRefundedAmountByCreditId(@Param("creditId") UUID creditId);

    Optional<SupplierCreditRefund> findByIdempotencyKey(UUID idempotencyKey);

    boolean existsBySupplierCreditIdAndPaymentReferenceIgnoreCase(
            UUID supplierCreditId,
            String paymentReference
    );

    List<SupplierCreditRefund>
    findBySupplierCreditIdOrderByRefundedAtAsc(UUID supplierCreditId);
}
