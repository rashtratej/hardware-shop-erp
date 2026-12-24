package com.hardwarestore.erp.payables.repository;

import com.hardwarestore.erp.payables.entity.SupplierCreditApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupplierCreditApplicationRepository
        extends JpaRepository<SupplierCreditApplication, UUID> {

    @Query("""
            select coalesce(sum(a.amount), 0)
            from SupplierCreditApplication a
            where a.supplierCredit.id = :creditId
            """)
    BigDecimal sumAppliedAmountByCreditId(@Param("creditId") UUID creditId);

    @Query("""
            select coalesce(sum(a.amount), 0)
            from SupplierCreditApplication a
            where a.supplierBill.id = :billId
            """)
    BigDecimal sumAppliedAmountByBillId(@Param("billId") UUID billId);

    Optional<SupplierCreditApplication> findByIdempotencyKey(UUID idempotencyKey);

    List<SupplierCreditApplication>
    findBySupplierCreditIdOrderByAppliedAtAsc(UUID supplierCreditId);

    List<SupplierCreditApplication>
    findBySupplierBillIdOrderByAppliedAtAsc(UUID supplierBillId);
}
