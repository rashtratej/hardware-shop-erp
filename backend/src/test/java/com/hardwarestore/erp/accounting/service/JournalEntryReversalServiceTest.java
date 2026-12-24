package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.dto.ReverseJournalRequest;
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

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JournalEntryReversalServiceTest {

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

    private final UUID originalId = UUID.randomUUID();
    private final UUID reversalId = UUID.randomUUID();
    private final UUID periodId = UUID.randomUUID();
    private final UUID creatorId = UUID.randomUUID();

    private JournalEntry original;
    private AccountingPeriod period;
    private AppUser creator;

    private final LocalDate reversalDate =
            LocalDate.of(2027, 4, 10);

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

        original = mock(JournalEntry.class);
        period = mock(AccountingPeriod.class);
        creator = mock(AppUser.class);

        lenient().when(original.getId()).thenReturn(originalId);
        lenient().when(original.getStatus())
                .thenReturn(JournalEntry.JournalStatus.POSTED);
        lenient().when(original.getJournalNumber())
                .thenReturn("JV/2027-28/000001");

        lenient().when(period.getId()).thenReturn(periodId);
        lenient().when(period.getPeriodName()).thenReturn("2027-2028");
        lenient().when(period.getStatus())
                .thenReturn(AccountingPeriod.PeriodStatus.OPEN);
        lenient().when(period.getStartDate())
                .thenReturn(LocalDate.of(2027, 4, 1));
        lenient().when(period.getEndDate())
                .thenReturn(LocalDate.of(2028, 3, 31));

        lenient().when(creator.getId()).thenReturn(creatorId);
        lenient().when(creator.getDisplayName()).thenReturn("Test Admin");
        lenient().when(creator.isActive()).thenReturn(true);

        lenient().when(accountingPeriodRepository.findOpenPeriodForDate(reversalDate))
                .thenReturn(Optional.of(period));

        lenient().when(journalEntryRepository.findByIdForUpdate(originalId))
                .thenReturn(Optional.of(original));

        lenient().when(journalEntryRepository.existsByReversalOfId(originalId))
                .thenReturn(false);

        lenient().when(appUserRepository.findById(creatorId))
                .thenReturn(Optional.of(creator));

        lenient().when(journalNumberService.next(reversalDate))
                .thenReturn(new JournalNumberService.NumberedJournal(
                        "2027-2028",
                        "JV/2027-28/000002"
                ));
    }

    @Test
    void rejectsReversalOfDraftJournal() {
        when(original.getStatus())
                .thenReturn(JournalEntry.JournalStatus.DRAFT);

        assertThrows(
                ResourceConflictException.class,
                () -> service.reverse(
                        originalId,
                        new ReverseJournalRequest(reversalDate, null),
                        creatorId
                )
        );

        verify(journalEntryRepository, never())
                .existsByReversalOfId(any());

        verify(journalEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsDuplicateReversal() {
        when(journalEntryRepository.existsByReversalOfId(originalId))
                .thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.reverse(
                        originalId,
                        new ReverseJournalRequest(reversalDate, null),
                        creatorId
                )
        );

        verify(appUserRepository, never()).findById(any());
        verify(journalEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void createsBalancedReversalWithSwappedAmountsAndInactiveAccount() {
        ChartOfAccount cash = mock(ChartOfAccount.class);
        ChartOfAccount capital = mock(ChartOfAccount.class);

        UUID cashId = UUID.randomUUID();
        UUID capitalId = UUID.randomUUID();

        when(cash.getId()).thenReturn(cashId);
        when(cash.getAccountCode()).thenReturn("1000");
        when(cash.getAccountName()).thenReturn("Cash");
        when(cash.isActive()).thenReturn(true);

        when(capital.getId()).thenReturn(capitalId);
        when(capital.getAccountCode()).thenReturn("3000");
        when(capital.getAccountName()).thenReturn("Capital");
        when(capital.isActive()).thenReturn(true);

        JournalLine originalDebit = JournalLine.debit(
                1,
                cash,
                new BigDecimal("125.00"),
                "Cash received"
        );

        JournalLine originalCredit = JournalLine.credit(
                2,
                capital,
                new BigDecimal("125.00"),
                "Owner capital"
        );

        // Simulate the account being deactivated after the original
        // journal was posted.
        when(cash.isActive()).thenReturn(false);

        when(journalLineRepository
                .findByJournalEntryIdOrderByLineNumberAsc(originalId))
                .thenReturn(List.of(originalDebit, originalCredit));

        AtomicReference<JournalEntry> savedEntry =
                new AtomicReference<>();

        when(journalEntryRepository.saveAndFlush(any(JournalEntry.class)))
                .thenAnswer(invocation -> {
                    JournalEntry saved = invocation.getArgument(0);
                    setEntityId(saved, reversalId);
                    savedEntry.set(saved);
                    return saved;
                });

        when(journalEntryRepository.findDetailedById(reversalId))
                .thenAnswer(invocation ->
                        Optional.of(savedEntry.get())
                );

        JournalEntryResponse response = service.reverse(
                originalId,
                new ReverseJournalRequest(reversalDate, null),
                creatorId
        );

        assertNotNull(response);
        assertEquals(reversalId, response.id());
        assertEquals("JV/2027-28/000002", response.journalNumber());
        assertEquals("DRAFT", response.status());
        assertEquals(reversalDate, response.journalDate());
        assertEquals("Reversal of JV/2027-28/000001", response.description());
        assertEquals(originalId, response.reversalOfId());
        assertEquals(periodId, response.accountingPeriodId());

        assertEquals(2, response.lines().size());

        // Original debit becomes reversal credit.
        assertEquals(
                new BigDecimal("0.00"),
                response.lines().get(0).debitAmount()
        );
        assertEquals(
                new BigDecimal("125.00"),
                response.lines().get(0).creditAmount()
        );

        // Original credit becomes reversal debit.
        assertEquals(
                new BigDecimal("125.00"),
                response.lines().get(1).debitAmount()
        );
        assertEquals(
                new BigDecimal("0.00"),
                response.lines().get(1).creditAmount()
        );

        assertEquals(
                new BigDecimal("125.00"),
                response.totalDebits()
        );
        assertEquals(
                new BigDecimal("125.00"),
                response.totalCredits()
        );

        assertFalse(cash.isActive());
        verify(entityManager).refresh(any(JournalEntry.class));
        verify(journalEntryRepository).saveAndFlush(any(JournalEntry.class));

        // Period lock must precede original journal lock.
        InOrder order = inOrder(
                accountingPeriodRepository,
                journalEntryRepository
        );

        order.verify(accountingPeriodRepository)
                .findOpenPeriodForDate(reversalDate);

        order.verify(journalEntryRepository)
                .findByIdForUpdate(originalId);
    }

    private void setEntityId(JournalEntry entry, UUID id) {
        try {
            Field field = JournalEntry.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(entry, id);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(
                    "Could not assign test journal ID.",
                    exception
            );
        }
    }
}
