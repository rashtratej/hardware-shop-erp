package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.dto.JournalLineResponse;
import com.hardwarestore.erp.accounting.dto.ReverseJournalRequest;
import com.hardwarestore.erp.accounting.entity.AccountingPeriod;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.entity.JournalEntry.JournalStatus;
import com.hardwarestore.erp.accounting.entity.JournalLine;
import com.hardwarestore.erp.accounting.repository.AccountingPeriodRepository;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.accounting.repository.JournalLineRepository;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class JournalEntryService {

    private final JournalEntryRepository journalEntryRepository;
    private final JournalLineRepository journalLineRepository;
    private final AccountingPeriodRepository accountingPeriodRepository;
    private final ChartOfAccountRepository chartOfAccountRepository;
    private final AppUserRepository appUserRepository;
    private final JournalNumberService journalNumberService;
    private final EntityManager entityManager;

    public JournalEntryService(
            JournalEntryRepository journalEntryRepository,
            JournalLineRepository journalLineRepository,
            AccountingPeriodRepository accountingPeriodRepository,
            ChartOfAccountRepository chartOfAccountRepository,
            AppUserRepository appUserRepository,
            JournalNumberService journalNumberService,
            EntityManager entityManager
    ) {
        this.journalEntryRepository = journalEntryRepository;
        this.journalLineRepository = journalLineRepository;
        this.accountingPeriodRepository = accountingPeriodRepository;
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.appUserRepository = appUserRepository;
        this.journalNumberService = journalNumberService;
        this.entityManager = entityManager;
    }

    @Transactional
    public JournalEntryResponse createDraft(
            CreateJournalRequest request,
            UUID creatorId
    ) {
        if (request == null) {
            throw new IllegalArgumentException("Journal request is required.");
        }

        String sourceType = request.sourceType() == null
                ? null
                : request.sourceType().trim();

        if (sourceType != null && sourceType.isBlank()) {
            sourceType = null;
        }

        if ((sourceType == null) != (request.sourceId() == null)) {
            throw new IllegalArgumentException(
                    "Source type and source ID must both be provided or both be null."
            );
        }

        if (sourceType != null
                && journalEntryRepository.existsBySourceTypeAndSourceId(
                        sourceType,
                        request.sourceId()
                )) {
            throw new ResourceConflictException(
                    "A journal entry already exists for this source."
            );
        }

        AccountingPeriod period =
                accountingPeriodRepository.findOpenPeriodForDate(
                                request.journalDate()
                        )
                        .orElseThrow(() -> new ResourceConflictException(
                                "No open accounting period exists for the journal date."
                        ));

        AppUser creator = findActiveUser(creatorId);

        String journalNumber =
                journalNumberService.next(request.journalDate())
                        .journalNumber();

        JournalEntry entry = JournalEntry.create(
                journalNumber,
                request.journalDate(),
                request.description(),
                period,
                sourceType,
                request.sourceId(),
                creator
        );

        try {
            JournalEntry saved = journalEntryRepository.saveAndFlush(entry);
            entityManager.refresh(saved);

            return toResponse(
                    journalEntryRepository.findDetailedById(saved.getId())
                            .orElseThrow(() -> new ResourceNotFoundException(
                                    "Created journal entry could not be retrieved."
                            ))
            );

        } catch (DataIntegrityViolationException exception) {
            throw new ResourceConflictException(
                    "Journal entry conflicts with an existing journal or accounting constraint."
            );
        }
    }

    @Transactional(readOnly = true)
    public JournalEntryResponse getById(UUID journalId) {
        return toResponse(findDetailedJournal(journalId));
    }

    @Transactional(readOnly = true)
    public Page<JournalEntryResponse> search(
            JournalStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            String sourceType,
            Pageable pageable
    ) {
        if (fromDate != null && toDate != null
                && toDate.isBefore(fromDate)) {
            throw new IllegalArgumentException(
                    "The end date cannot be before the start date."
            );
        }

        String normalizedSourceType = sourceType == null
                ? null
                : sourceType.trim();

        if (normalizedSourceType != null
                && normalizedSourceType.isBlank()) {
            normalizedSourceType = null;
        }

        final String sourceTypeFilter = normalizedSourceType;

        Specification<JournalEntry> specification = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new java.util.ArrayList<>();

            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }

            if (fromDate != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                        root.get("journalDate"), fromDate
                ));
            }

            if (toDate != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(
                        root.get("journalDate"), toDate
                ));
            }

            if (sourceTypeFilter != null) {
                predicates.add(criteriaBuilder.equal(
                        root.get("sourceType"), sourceTypeFilter
                ));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };

        return journalEntryRepository.findAll(specification, pageable)
                .map(this::toResponse);
    }

    @Transactional
    public JournalEntryResponse addLine(
            UUID journalId,
            AddJournalLineRequest request
    ) {
        if (request == null) {
            throw new IllegalArgumentException(
                    "Journal line request is required."
            );
        }

        JournalEntry entry = findJournalForUpdate(journalId);
        requireDraft(entry);

        ChartOfAccount account = chartOfAccountRepository
                .findById(request.accountId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Chart of account not found."
                ));

        if (!account.isActive()) {
            throw new ResourceConflictException(
                    "Journal lines can only use active accounts."
            );
        }

        int nextLineNumber = entry.getLines()
                .stream()
                .map(JournalLine::getLineNumber)
                .max(Comparator.naturalOrder())
                .orElse(0) + 1;

        JournalLine line;

        if (request.debitAmount().signum() > 0
                && request.creditAmount().signum() == 0) {

            line = JournalLine.debit(
                    nextLineNumber,
                    account,
                    request.debitAmount(),
                    request.description()
            );

        } else if (request.creditAmount().signum() > 0
                && request.debitAmount().signum() == 0) {

            line = JournalLine.credit(
                    nextLineNumber,
                    account,
                    request.creditAmount(),
                    request.description()
            );

        } else {
            throw new IllegalArgumentException(
                    "Exactly one of debit amount or credit amount must be positive."
            );
        }

        entry.addLine(line);

        entityManager.flush();

        return toResponse(findDetailedJournal(journalId));
    }

    @Transactional
    public JournalEntryResponse removeLine(
            UUID journalId,
            UUID lineId
    ) {
        JournalEntry entry = findJournalForUpdate(journalId);
        requireDraft(entry);

        JournalLine line = entry.getLines()
                .stream()
                .filter(existing -> existing.getId().equals(lineId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Journal line not found."
                ));

        entry.removeLine(line);

        entityManager.flush();

        return toResponse(findDetailedJournal(journalId));
    }

    @Transactional
    public JournalEntryResponse reverse(
            UUID originalJournalId,
            ReverseJournalRequest request,
            UUID creatorId
    ) {
        if (request == null || request.reversalDate() == null) {
            throw new IllegalArgumentException(
                    "A reversal date is required."
            );
        }

        // Lock order is accounting period first, then journal.
        AccountingPeriod period =
                accountingPeriodRepository.findOpenPeriodForDate(
                                request.reversalDate()
                        )
                        .orElseThrow(() -> new ResourceConflictException(
                                "No open accounting period exists for the reversal date."
                        ));

        JournalEntry original = findJournalForUpdate(originalJournalId);

        if (original.getStatus() != JournalStatus.POSTED) {
            throw new ResourceConflictException(
                    "Only posted journal entries can be reversed."
            );
        }

        if (journalEntryRepository.existsByReversalOfId(originalJournalId)) {
            throw new ResourceConflictException(
                    "This journal entry has already been reversed."
            );
        }

        AppUser creator = findActiveUser(creatorId);

        String description = request.description() == null
                || request.description().isBlank()
                ? "Reversal of " + original.getJournalNumber()
                : request.description().trim();

        String journalNumber =
                journalNumberService.next(request.reversalDate())
                        .journalNumber();

        JournalEntry reversal = JournalEntry.createReversal(
                journalNumber,
                request.reversalDate(),
                description,
                period,
                original,
                creator
        );

        List<JournalLine> originalLines =
                journalLineRepository.findByJournalEntryIdOrderByLineNumberAsc(
                        originalJournalId
                );

        int lineNumber = 1;

        for (JournalLine originalLine : originalLines) {
            JournalLine reversalLine;

            if (originalLine.getDebitAmount().signum() > 0) {
                reversalLine = JournalLine.reversalCredit(
                        lineNumber++,
                        originalLine.getAccount(),
                        originalLine.getDebitAmount(),
                        originalLine.getDescription()
                );
            } else {
                reversalLine = JournalLine.reversalDebit(
                        lineNumber++,
                        originalLine.getAccount(),
                        originalLine.getCreditAmount(),
                        originalLine.getDescription()
                );
            }

            reversal.addLine(reversalLine);
        }

        try {
            JournalEntry saved =
                    journalEntryRepository.saveAndFlush(reversal);

            entityManager.refresh(saved);

            return toResponse(
                    journalEntryRepository.findDetailedById(saved.getId())
                            .orElseThrow(() -> new ResourceNotFoundException(
                                    "Created reversal journal could not be retrieved."
                            ))
            );
        } catch (DataIntegrityViolationException exception) {
            throw new ResourceConflictException(
                    "The journal reversal conflicts with an existing reversal "
                            + "or accounting constraint."
            );
        }
    }

    @Transactional
    public JournalEntryResponse post(
            UUID journalId,
            UUID posterId
    ) {
        // Read only to discover the period ID. Do not acquire the journal
        // lock before the accounting-period lock.
        JournalEntry initialEntry = journalEntryRepository.findById(journalId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Journal entry not found."
                ));

        UUID periodId = initialEntry.getAccountingPeriod().getId();

        // Standard lock order: accounting period first, journal second.
        AccountingPeriod period =
                accountingPeriodRepository.findByIdForUpdate(periodId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Accounting period not found."
                        ));

        JournalEntry entry = findJournalForUpdate(journalId);

        if (!entry.getAccountingPeriod().getId().equals(periodId)) {
            throw new ResourceConflictException(
                    "Journal accounting period changed during posting."
            );
        }

        requireDraft(entry);

        if (period.getStatus() != AccountingPeriod.PeriodStatus.OPEN) {
            throw new ResourceConflictException(
                    "Cannot post a journal to a closed accounting period."
            );
        }

        if (entry.getJournalDate().isBefore(period.getStartDate())
                || entry.getJournalDate().isAfter(period.getEndDate())) {
            throw new ResourceConflictException(
                    "Journal date is outside its accounting period."
            );
        }

        AppUser poster = findActiveUser(posterId);

        List<JournalLine> lines =
                journalLineRepository.findByJournalEntryIdOrderByLineNumberAsc(
                        journalId
                );

        if (lines.size() < 2) {
            throw new ResourceConflictException(
                    "A journal entry must contain at least two lines before posting."
            );
        }

        for (JournalLine line : lines) {
            if (!entry.isReversal() && !line.getAccount().isActive()) {
                throw new ResourceConflictException(
                        "Cannot post a journal containing an inactive account."
                );
            }
        }

        BigDecimal totalDebits =
                journalLineRepository.sumDebits(journalId);

        BigDecimal totalCredits =
                journalLineRepository.sumCredits(journalId);

        if (totalDebits.signum() <= 0) {
            throw new ResourceConflictException(
                    "Journal total debits must be greater than zero."
            );
        }

        if (totalDebits.compareTo(totalCredits) != 0) {
            throw new ResourceConflictException(
                    "Journal entry is not balanced. Total debits must equal total credits."
            );
        }

        entry.markPosted(poster);

        entityManager.flush();

        return toResponse(findDetailedJournal(journalId));
    }

    private JournalEntry findJournalForUpdate(UUID journalId) {
        return journalEntryRepository.findByIdForUpdate(journalId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Journal entry not found."
                ));
    }

    private JournalEntry findDetailedJournal(UUID journalId) {
        return journalEntryRepository.findDetailedById(journalId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Journal entry not found."
                ));
    }

    private AppUser findActiveUser(UUID userId) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User account not found."
                ));

        if (!user.isActive()) {
            throw new ResourceConflictException(
                    "An active user account is required."
            );
        }

        return user;
    }

    private void requireDraft(JournalEntry entry) {
        if (entry.getStatus() != JournalStatus.DRAFT) {
            throw new ResourceConflictException(
                    "Posted journal entries are immutable."
            );
        }
    }

    private JournalEntryResponse toResponse(JournalEntry entry) {
        AccountingPeriod period = entry.getAccountingPeriod();
        AppUser creator = entry.getCreatedBy();
        AppUser poster = entry.getPostedBy();

        List<JournalLineResponse> lineResponses =
                entry.getLines()
                        .stream()
                        .map(this::toLineResponse)
                        .toList();

        BigDecimal totalDebits = lineResponses.stream()
                .map(JournalLineResponse::debitAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalCredits = lineResponses.stream()
                .map(JournalLineResponse::creditAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new JournalEntryResponse(
                entry.getId(),
                entry.getJournalNumber(),
                entry.getJournalDate(),
                entry.getDescription(),
                entry.getStatus().name(),
                period.getId(),
                period.getPeriodName(),
                entry.getSourceType(),
                entry.getSourceId(),
                entry.getReversalOf() == null
                        ? null
                        : entry.getReversalOf().getId(),
                creator.getId(),
                creator.getDisplayName(),
                poster == null ? null : poster.getId(),
                poster == null ? null : poster.getDisplayName(),
                entry.getCreatedAt(),
                entry.getPostedAt(),
                totalDebits,
                totalCredits,
                lineResponses
        );
    }

    private JournalLineResponse toLineResponse(JournalLine line) {
        ChartOfAccount account = line.getAccount();

        return new JournalLineResponse(
                line.getId(),
                line.getLineNumber(),
                account.getId(),
                account.getAccountCode(),
                account.getAccountName(),
                line.getDescription(),
                line.getDebitAmount(),
                line.getCreditAmount()
        );
    }
}
