
package com.hardwarestore.erp.accounting.repository;

import com.hardwarestore.erp.accounting.entity.JournalLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface JournalLineRepository
        extends JpaRepository<JournalLine, UUID> {

    List<JournalLine> findByJournalEntryIdOrderByLineNumberAsc(
            UUID journalEntryId
    );

    @Query("""
            SELECT COALESCE(SUM(l.debitAmount), 0)
            FROM JournalLine l
            WHERE l.journalEntry.id = :journalEntryId
            """)
    BigDecimal sumDebits(@Param("journalEntryId") UUID journalEntryId);

    @Query("""
            SELECT COALESCE(SUM(l.creditAmount), 0)
            FROM JournalLine l
            WHERE l.journalEntry.id = :journalEntryId
            """)
    BigDecimal sumCredits(@Param("journalEntryId") UUID journalEntryId);

    long countByJournalEntryId(UUID journalEntryId);
}
