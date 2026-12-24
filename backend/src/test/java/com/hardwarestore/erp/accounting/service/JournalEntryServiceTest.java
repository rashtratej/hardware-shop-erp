package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.entity.AccountingPeriod;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.entity.JournalLine;

import com.hardwarestore.erp.accounting.repository.AccountingPeriodRepository;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.accounting.repository.JournalLineRepository;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JournalEntryServiceTest {

    @Mock
    private JournalEntryRepository journalEntryRepository;

    @Mock
    private JournalLineRepository journalLineRepository;

    @Mock
    private AccountingPeriodRepository accountingPeriodRepository;

    @Mock
    private ChartOfAccountRepository chartOfAccountRepository;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private JournalNumberService journalNumberService;

    @Mock
    private EntityManager entityManager;

    private JournalEntryService service;

    private UUID journalId;
    private UUID periodId;
    private UUID posterId;

    private JournalEntry entry;
    private AccountingPeriod period;
    private AppUser poster;

    @BeforeEach
    void setUp() {
        service = new JournalEntryService(
                journalEntryRepository,
                journalLineRepository,
                accountingPeriodRepository,
                chartOfAccountRepository,
                appUserRepository,
                journalNumberService,
                entityManager
        );

        journalId = UUID.randomUUID();
        periodId = UUID.randomUUID();
        posterId = UUID.randomUUID();

        entry = mock(JournalEntry.class);
        period = mock(AccountingPeriod.class);
        poster = mock(AppUser.class);
    }

    private void stubJournalAndPeriod() {
        when(entry.getStatus()).thenReturn(JournalEntry.JournalStatus.DRAFT);
        when(entry.getAccountingPeriod()).thenReturn(period);
        when(period.getId()).thenReturn(periodId);

        when(journalEntryRepository.findById(journalId))
                .thenReturn(Optional.of(entry));

        when(accountingPeriodRepository.findByIdForUpdate(periodId))
                .thenReturn(Optional.of(period));

        when(journalEntryRepository.findByIdForUpdate(journalId))
                .thenReturn(Optional.of(entry));
    }

    private void stubOpenPeriodDates() {
        when(period.getStatus())
                .thenReturn(AccountingPeriod.PeriodStatus.OPEN);

        when(period.getStartDate())
                .thenReturn(LocalDate.of(2026, 4, 1));

        when(period.getEndDate())
                .thenReturn(LocalDate.of(2027, 3, 31));
    }

    private void stubActivePoster() {
        when(poster.isActive()).thenReturn(true);

        when(appUserRepository.findById(posterId))
                .thenReturn(Optional.of(poster));
    }

    private void stubJournalDate() {
        when(entry.getJournalDate())
                .thenReturn(LocalDate.of(2026, 12, 1));
    }

    private ChartOfAccount mockAccount(
            String code,
            String name
    ) {
        ChartOfAccount account = mock(ChartOfAccount.class);

        when(account.isActive()).thenReturn(true);

        return account;
    }

    @Test
    void rejectsPostingWhenPeriodIsClosed() {
        stubJournalAndPeriod();

        when(period.getStatus())
                .thenReturn(AccountingPeriod.PeriodStatus.CLOSED);

        assertThrows(
                ResourceConflictException.class,
                () -> service.post(journalId, posterId)
        );

        verify(journalEntryRepository).findById(journalId);
        verify(accountingPeriodRepository).findByIdForUpdate(periodId);
        verify(journalEntryRepository).findByIdForUpdate(journalId);

        verify(entry, never()).markPosted(any());
        verify(entityManager, never()).flush();
    }

    @Test
    void rejectsPostingWhenJournalIsUnbalanced() {
        stubJournalAndPeriod();
        stubOpenPeriodDates();
        stubJournalDate();
        stubActivePoster();

        ChartOfAccount debitAccount =
                mockAccount("1000", "Cash");

        ChartOfAccount creditAccount =
                mockAccount("3000", "Capital");

        JournalLine debit = JournalLine.debit(
                1,
                debitAccount,
                new BigDecimal("100.00"),
                "Cash"
        );

        JournalLine credit = JournalLine.credit(
                2,
                creditAccount,
                new BigDecimal("80.00"),
                "Capital"
        );

        when(journalLineRepository
                .findByJournalEntryIdOrderByLineNumberAsc(journalId))
                .thenReturn(List.of(debit, credit));

        when(journalLineRepository.sumDebits(journalId))
                .thenReturn(new BigDecimal("100.00"));

        when(journalLineRepository.sumCredits(journalId))
                .thenReturn(new BigDecimal("80.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.post(journalId, posterId)
        );

        verify(entry, never()).markPosted(any());
        verify(entityManager, never()).flush();
    }

    @Test
    void rejectsPostingWhenJournalHasFewerThanTwoLines() {
        stubJournalAndPeriod();
        stubOpenPeriodDates();
        stubJournalDate();
        stubActivePoster();

        when(journalLineRepository
                .findByJournalEntryIdOrderByLineNumberAsc(journalId))
                .thenReturn(List.of());

        assertThrows(
                ResourceConflictException.class,
                () -> service.post(journalId, posterId)
        );

        verify(journalLineRepository, never()).sumDebits(journalId);
        verify(journalLineRepository, never()).sumCredits(journalId);
        verify(entry, never()).markPosted(any());
        verify(entityManager, never()).flush();
    }

    @Test
    void acquiresAccountingPeriodLockBeforeJournalLock() {
        stubJournalAndPeriod();
        stubOpenPeriodDates();
        stubJournalDate();
        stubActivePoster();

        when(journalLineRepository
                .findByJournalEntryIdOrderByLineNumberAsc(journalId))
                .thenReturn(List.of());

        assertThrows(
                ResourceConflictException.class,
                () -> service.post(journalId, posterId)
        );

        InOrder order = inOrder(
                journalEntryRepository,
                accountingPeriodRepository
        );

        order.verify(journalEntryRepository).findById(journalId);

        order.verify(accountingPeriodRepository)
                .findByIdForUpdate(periodId);

        order.verify(journalEntryRepository)
                .findByIdForUpdate(journalId);
    }

    @Test
    void successfullyPostsBalancedJournal() {
        stubJournalAndPeriod();
        stubOpenPeriodDates();
        stubJournalDate();
        stubActivePoster();

        ChartOfAccount debitAccount =
                mockAccount("1000", "Cash");

        ChartOfAccount creditAccount =
                mockAccount("3000", "Capital");

        when(entry.getId()).thenReturn(journalId);

        when(debitAccount.getId()).thenReturn(UUID.randomUUID());
        when(debitAccount.getAccountCode()).thenReturn("1000");
        when(debitAccount.getAccountName()).thenReturn("Cash");

        when(creditAccount.getId()).thenReturn(UUID.randomUUID());
        when(creditAccount.getAccountCode()).thenReturn("3000");
        when(creditAccount.getAccountName()).thenReturn("Capital");

        JournalLine debit = JournalLine.debit(
                1,
                debitAccount,
                new BigDecimal("100.00"),
                "Cash received"
        );

        JournalLine credit = JournalLine.credit(
                2,
                creditAccount,
                new BigDecimal("100.00"),
                "Owner capital"
        );

        List<JournalLine> lines = List.of(debit, credit);

        when(journalLineRepository
                .findByJournalEntryIdOrderByLineNumberAsc(journalId))
                .thenReturn(lines);

        when(journalLineRepository.sumDebits(journalId))
                .thenReturn(new BigDecimal("100.00"));

        when(journalLineRepository.sumCredits(journalId))
                .thenReturn(new BigDecimal("100.00"));

        when(entry.getJournalNumber())
                .thenReturn("JV/2026-27/000001");

        when(entry.getDescription())
                .thenReturn("Test journal");

        when(entry.getCreatedBy())
                .thenReturn(poster);

        when(entry.getCreatedAt())
                .thenReturn(Instant.parse("2026-12-01T10:00:00Z"));

        when(entry.getPostedAt())
                .thenReturn(Instant.parse("2026-12-01T10:05:00Z"));

        when(entry.getPostedBy())
                .thenReturn(poster);

        when(entry.getLines())
                .thenReturn(lines);

        when(poster.getId()).thenReturn(posterId);
        when(poster.getDisplayName()).thenReturn("Test Admin");

        when(period.getPeriodName())
                .thenReturn("2026-2027");

        // First status read is the draft validation.
        // The second is the response mapping after posting.
        when(entry.getStatus()).thenReturn(
                JournalEntry.JournalStatus.DRAFT,
                JournalEntry.JournalStatus.POSTED
        );

        when(journalEntryRepository.findDetailedById(journalId))
                .thenReturn(Optional.of(entry));

        JournalEntryResponse response =
                service.post(journalId, posterId);

        assertNotNull(response);
        assertEquals(journalId, response.id());
        assertEquals("JV/2026-27/000001", response.journalNumber());
        assertEquals("POSTED", response.status());
        assertEquals(periodId, response.accountingPeriodId());
        assertEquals("2026-2027", response.accountingPeriodName());

        assertEquals(
                new BigDecimal("100.00"),
                response.totalDebits()
        );

        assertEquals(
                new BigDecimal("100.00"),
                response.totalCredits()
        );

        assertEquals(2, response.lines().size());

        verify(entry).markPosted(poster);
        verify(entityManager).flush();
        verify(journalEntryRepository).findDetailedById(journalId);
    }
}
