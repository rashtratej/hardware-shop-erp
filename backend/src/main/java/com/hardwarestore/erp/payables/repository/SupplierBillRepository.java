package com.hardwarestore.erp.payables.repository;

import com.hardwarestore.erp.payables.entity.SupplierBill;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SupplierBillRepository
        extends JpaRepository<SupplierBill, UUID> {

    boolean existsBySupplierIdAndSupplierInvoiceNumberIgnoreCase(
            UUID supplierId,
            String supplierInvoiceNumber
    );

    @Query(
            value = """
            select b
            from SupplierBill b
            where (:status is null or b.status = :status)
              and (:supplierId is null or b.supplier.id = :supplierId)
            """,
            countQuery = """
            select count(b)
            from SupplierBill b
            where (:status is null or b.status = :status)
              and (:supplierId is null or b.supplier.id = :supplierId)
            """
    )
    Page<SupplierBill> search(
            @Param("status") String status,
            @Param("supplierId") UUID supplierId,
            Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from SupplierBill b where b.id = :id")
    Optional<SupplierBill> findByIdForUpdate(
            @Param("id") UUID id
    );
}