
package com.hardwarestore.erp.accounting.repository;

import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.entity.JournalEntry.JournalStatus;
import com.hardwarestore.erp.accounting.entity.JournalLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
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
    BigDecimal sumDebits(
            @Param("journalEntryId") UUID journalEntryId
    );

    @Query("""
            SELECT COALESCE(SUM(l.creditAmount), 0)
            FROM JournalLine l
            WHERE l.journalEntry.id = :journalEntryId
            """)
    BigDecimal sumCredits(
            @Param("journalEntryId") UUID journalEntryId
    );

    long countByJournalEntryId(UUID journalEntryId);

    @Query("""
            SELECT
                l.account.id AS accountId,
                COALESCE(SUM(l.debitAmount), 0) AS totalDebits,
                COALESCE(SUM(l.creditAmount), 0) AS totalCredits
            FROM JournalLine l
            WHERE l.journalEntry.status = :status
              AND l.journalEntry.journalDate <= :asOfDate
            GROUP BY l.account.id
            """)
    List<AccountTotals> findAccountTotalsAsOf(
            @Param("status") JournalStatus status,
            @Param("asOfDate") LocalDate asOfDate
    );

    interface AccountTotals {
        UUID getAccountId();

        BigDecimal getTotalDebits();

        BigDecimal getTotalCredits();
    }
}
