package com.hardwarestore.erp.salesreturn.repository;

import com.hardwarestore.erp.salesreturn.entity.CreditNoteLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CreditNoteLineRepository
        extends JpaRepository<CreditNoteLine, UUID> {

    List<CreditNoteLine> findByCreditNoteIdOrderByCreatedAtAsc(UUID creditNoteId);
}
