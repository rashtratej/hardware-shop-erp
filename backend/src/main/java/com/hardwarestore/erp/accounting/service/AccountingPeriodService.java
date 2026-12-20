
package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.AccountingPeriodRequest;
import com.hardwarestore.erp.accounting.dto.AccountingPeriodResponse;
import com.hardwarestore.erp.accounting.entity.AccountingPeriod;
import com.hardwarestore.erp.accounting.entity.JournalEntry.JournalStatus;
import com.hardwarestore.erp.accounting.repository.AccountingPeriodRepository;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AccountingPeriodService {

    private final AccountingPeriodRepository periodRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final AppUserRepository appUserRepository;
    private final EntityManager entityManager;

    public AccountingPeriodService(
            AccountingPeriodRepository periodRepository,
            JournalEntryRepository journalEntryRepository,
            AppUserRepository appUserRepository,
            EntityManager entityManager
    ) {
        this.periodRepository = periodRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.appUserRepository = appUserRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<AccountingPeriodResponse> getAllPeriods() {
        return periodRepository.findAllByOrderByStartDateDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AccountingPeriodResponse createPeriod(
            AccountingPeriodRequest request
    ) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException(
                    "Period end date cannot be before its start date."
            );
        }

        if (periodRepository.findByPeriodName(
                request.periodName().trim()
        ).isPresent()) {
            throw new ResourceConflictException(
                    "An accounting period with this name already exists."
            );
        }

        AccountingPeriod period = AccountingPeriod.create(
                request.periodName(),
                request.startDate(),
                request.endDate()
        );

        try {
            AccountingPeriod savedPeriod =
                    periodRepository.saveAndFlush(period);

            entityManager.refresh(savedPeriod);

            return toResponse(savedPeriod);

        } catch (DataIntegrityViolationException exception) {
            throw new ResourceConflictException(
                    "The accounting period overlaps an existing period "
                            + "or its name is already in use."
            );
        }
    }

    @Transactional
    public AccountingPeriodResponse closePeriod(
            UUID periodId,
            UUID adminId
    ) {
        AccountingPeriod period = periodRepository.findByIdForUpdate(periodId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Accounting period not found."
                ));

        AppUser admin = appUserRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Administrator account not found."
                ));

        if (!admin.isActive() || !"ADMIN".equals(admin.getRole())) {
            throw new IllegalStateException(
                    "An active administrator is required to close an accounting period."
            );
        }

        if (period.getStatus() == AccountingPeriod.PeriodStatus.CLOSED) {
            throw new ResourceConflictException(
                    "Accounting period is already closed."
            );
        }

        boolean hasDraftJournals =
                journalEntryRepository.existsByAccountingPeriodIdAndStatus(
                        periodId,
                        JournalStatus.DRAFT
                );

        if (hasDraftJournals) {
            throw new ResourceConflictException(
                    "Cannot close this period while draft journal entries exist. "
                            + "Post or resolve all draft journals first."
            );
        }

        period.close(admin);

        return toResponse(period);
    }

    private AccountingPeriodResponse toResponse(
            AccountingPeriod period
    ) {
        AppUser closedBy = period.getClosedBy();

        return new AccountingPeriodResponse(
                period.getId(),
                period.getPeriodName(),
                period.getStartDate(),
                period.getEndDate(),
                period.getStatus().name(),
                period.getClosedAt(),
                closedBy == null ? null : closedBy.getId(),
                closedBy == null ? null : closedBy.getDisplayName(),
                period.getCreatedAt()
        );
    }
}
