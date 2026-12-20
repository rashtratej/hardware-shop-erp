
package com.hardwarestore.erp.accounting.repository;

import com.hardwarestore.erp.accounting.entity.AccountingPeriod;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountingPeriodRepository
        extends JpaRepository<AccountingPeriod, UUID> {

    Optional<AccountingPeriod> findByPeriodName(String periodName);

    List<AccountingPeriod> findAllByOrderByStartDateDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p FROM AccountingPeriod p
            WHERE p.status = com.hardwarestore.erp.accounting.entity.AccountingPeriod.PeriodStatus.OPEN
              AND :journalDate BETWEEN p.startDate AND p.endDate
            """)
    Optional<AccountingPeriod> findOpenPeriodForDate(
            @Param("journalDate") LocalDate journalDate
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM AccountingPeriod p WHERE p.id = :id")
    Optional<AccountingPeriod> findByIdForUpdate(@Param("id") UUID id);
}
