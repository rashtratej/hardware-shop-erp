
package com.hardwarestore.erp.accounting.repository;

import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.entity.JournalEntry.JournalStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface JournalEntryRepository
        extends JpaRepository<JournalEntry, UUID> {

    Optional<JournalEntry> findByJournalNumber(String journalNumber);

    Optional<JournalEntry> findBySourceTypeAndSourceId(
            String sourceType,
            UUID sourceId
    );

    Optional<JournalEntry> findByReversalOfId(UUID originalJournalId);

    boolean existsBySourceTypeAndSourceId(
            String sourceType,
            UUID sourceId
    );

    boolean existsByReversalOfId(UUID originalJournalId);

    boolean existsByAccountingPeriodIdAndStatus(
            UUID accountingPeriodId,
            JournalStatus status
    );

    @Query("""
            SELECT DISTINCT j
            FROM JournalEntry j
            LEFT JOIN FETCH j.lines
            LEFT JOIN FETCH j.accountingPeriod
            WHERE j.id = :id
            """)
    Optional<JournalEntry> findDetailedById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM JournalEntry j WHERE j.id = :id")
    Optional<JournalEntry> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            SELECT j FROM JournalEntry j
            WHERE (:status IS NULL OR j.status = :status)
              AND (:fromDate IS NULL OR j.journalDate >= :fromDate)
              AND (:toDate IS NULL OR j.journalDate <= :toDate)
              AND (:sourceType IS NULL OR j.sourceType = :sourceType)
            ORDER BY j.journalDate DESC, j.journalNumber DESC
            """)
    Page<JournalEntry> search(
            @Param("status") JournalStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("sourceType") String sourceType,
            Pageable pageable
    );
}