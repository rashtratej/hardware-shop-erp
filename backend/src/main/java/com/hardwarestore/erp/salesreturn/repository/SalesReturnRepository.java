package com.hardwarestore.erp.salesreturn.repository;

import com.hardwarestore.erp.salesreturn.entity.SalesReturn;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SalesReturnRepository extends JpaRepository<SalesReturn, UUID> {

    List<SalesReturn> findByInvoiceIdOrderByCreatedAtDesc(UUID invoiceId);
    List<SalesReturn> findAllByOrderByCreatedAtAsc();

    List<SalesReturn> findAllByOrderByCreatedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SalesReturn r where r.id = :id")
    Optional<SalesReturn> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByReturnNumber(String returnNumber);
}
