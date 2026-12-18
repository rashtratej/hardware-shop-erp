package com.hardwarestore.erp.salesreturn.repository;

import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CreditNoteRepository extends JpaRepository<CreditNote, UUID> {

    Optional<CreditNote> findBySalesReturnId(UUID salesReturnId);

    List<CreditNote> findByCustomerIdOrderByIssueDateDesc(UUID customerId);

    List<CreditNote> findAllByOrderByIssueDateDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CreditNote c where c.id = :id")
    Optional<CreditNote> findByIdForUpdate(@Param("id") UUID id);
}
