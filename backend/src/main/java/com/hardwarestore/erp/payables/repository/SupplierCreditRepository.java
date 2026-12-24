package com.hardwarestore.erp.payables.repository;

import com.hardwarestore.erp.payables.entity.SupplierCredit;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SupplierCreditRepository
        extends JpaRepository<SupplierCredit, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SupplierCredit c where c.id = :id")
    Optional<SupplierCredit> findByIdForUpdate(@Param("id") UUID id);

    Optional<SupplierCredit> findBySupplierReturnId(UUID supplierReturnId);

    boolean existsByCreditNumber(String creditNumber);
}
