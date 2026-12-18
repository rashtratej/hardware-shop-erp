package com.hardwarestore.erp.payables.repository;

import com.hardwarestore.erp.payables.entity.SupplierBillPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface SupplierBillPaymentRepository
        extends JpaRepository<SupplierBillPayment, UUID> {

    @Query("""
            select coalesce(sum(p.amount), 0)
            from SupplierBillPayment p
            where p.supplierBill.id = :billId
            """)
    BigDecimal sumAmountBySupplierBillId(@Param("billId") UUID billId);

    List<SupplierBillPayment> findBySupplierBillIdOrderByPaidAtAsc(UUID supplierBillId);

    boolean existsBySupplierBillIdAndPaymentReferenceIgnoreCase(
            UUID supplierBillId, String paymentReference);
}
