package com.hardwarestore.erp.payables.repository;

import com.hardwarestore.erp.payables.entity.SupplierReturn;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SupplierReturnRepository
        extends JpaRepository<SupplierReturn, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SupplierReturn r where r.id = :id")
    Optional<SupplierReturn> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByReturnNumber(String returnNumber);
}
