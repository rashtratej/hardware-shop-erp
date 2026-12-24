package com.hardwarestore.erp.salesreturn.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CreditNoteAccountingServiceTest {
    @Mock
    private ShopSettingsRepository settingsRepository;

    @Mock
    private ChartOfAccountRepository accountRepository;

    @Mock
    private JournalEntryRepository journalEntryRepository;

    @Mock
    private JournalEntryService journalService;

    @Mock
    private ShopSettings settings;

    private CreditNoteAccountingService service;

    private final UUID creditNoteId = UUID.randomUUID();
    private final UUID issuerId = UUID.randomUUID();
    private final UUID journalId = UUID.randomUUID();

    private final Map<String, ChartOfAccount> accounts = new HashMap<>();

    @BeforeEach
    void setUp() {
        service = new CreditNoteAccountingService(
                settingsRepository,
                accountRepository,
                journalEntryRepository,
                journalService
        );

        when(settingsRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(settings));
        when(settings.isAccountingEnabled()).thenReturn(true);
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 4, 1));

        when(journalEntryRepository.findBySourceTypeAndSourceId(
                anyString(), any(UUID.class)))
                .thenReturn(Optional.empty());

        for (String code : List.of("1100", "4010", "2200", "2210", "2220")) {
            ChartOfAccount account = mock(ChartOfAccount.class);
            when(account.getId()).thenReturn(UUID.randomUUID());
            when(account.isActive()).thenReturn(true);
            accounts.put(code, account);
            when(accountRepository.findByAccountCode(code))
                    .thenReturn(Optional.of(account));
        }

        JournalEntryResponse journal = mock(JournalEntryResponse.class);
        when(journal.id()).thenReturn(journalId);
        when(journalService.createDraft(
                any(CreateJournalRequest.class), any(UUID.class)))
                .thenReturn(journal);
    }

    @Test
    void postsIntraStateCreditNoteAndReversesCgstAndSgst() {
        CreditNote note = creditNote(
                "100.00", "9.00", "9.00", "0.00", "118.00");

        service.postCreditNote(note);

        List<AddJournalLineRequest> lines = captureLines(4);

        assertLine(lines.get(0), "4010", "100.00", "0.00");
        assertLine(lines.get(1), "1100", "0.00", "118.00");
        assertLine(lines.get(2), "2200", "9.00", "0.00");
        assertLine(lines.get(3), "2210", "9.00", "0.00");

        assertBalanced(lines);
        verify(journalService).post(journalId, issuerId);
        verify(accountRepository, never()).findByAccountCode("2220");
    }

    @Test
    void postsInterStateCreditNoteAndReversesIgstOnly() {
        CreditNote note = creditNote(
                "100.00", "0.00", "0.00", "18.00", "118.00");

        service.postCreditNote(note);

        List<AddJournalLineRequest> lines = captureLines(3);

        assertLine(lines.get(0), "4010", "100.00", "0.00");
        assertLine(lines.get(1), "1100", "0.00", "118.00");
        assertLine(lines.get(2), "2220", "18.00", "0.00");

        assertBalanced(lines);
        verify(accountRepository, never()).findByAccountCode("2200");
        verify(accountRepository, never()).findByAccountCode("2210");
    }

    @Test
    void doesNotPostWhenAccountingIsDisabled() {
        when(settings.isAccountingEnabled()).thenReturn(false);

        service.postCreditNote(creditNote(
                "100.00", "9.00", "9.00", "0.00", "118.00"));

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void doesNotPostCreditNoteBeforeAccountingGoLiveDate() {
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2027, 1, 1));

        service.postCreditNote(creditNote(
                "100.00", "9.00", "9.00", "0.00", "118.00"));

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void rejectsMissingAccountingGoLiveDate() {
        when(settings.getAccountingGoLiveDate()).thenReturn(null);

        assertThrows(
                ResourceConflictException.class,
                () -> service.postCreditNote(creditNote(
                        "100.00", "9.00", "9.00", "0.00", "118.00"))
        );

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void rejectsCreditNoteWhoseTotalDoesNotMatchTaxComponents() {
        assertThrows(
                ResourceConflictException.class,
                () -> service.postCreditNote(creditNote(
                        "100.00", "9.00", "9.00", "0.00", "119.00"))
        );

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void rejectsDuplicateAccountingJournal() {
        when(journalEntryRepository.findBySourceTypeAndSourceId(
                "CUSTOMER_CREDIT_NOTE", creditNoteId))
                .thenReturn(Optional.of(mock(
                        com.hardwarestore.erp.accounting.entity.JournalEntry.class)));

        assertThrows(
                ResourceConflictException.class,
                () -> service.postCreditNote(creditNote(
                        "100.00", "9.00", "9.00", "0.00", "118.00"))
        );

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void rejectsMissingRequiredAccountingAccount() {
        when(accountRepository.findByAccountCode("4010"))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.postCreditNote(creditNote(
                        "100.00", "9.00", "9.00", "0.00", "118.00"))
        );

        verify(journalService, never()).createDraft(any(), any());
    }

    private CreditNote creditNote(
            String taxable,
            String cgst,
            String sgst,
            String igst,
            String grandTotal
    ) {
        CreditNote note = mock(CreditNote.class);
        AppUser issuer = mock(AppUser.class);

        when(issuer.getId()).thenReturn(issuerId);
        when(note.getId()).thenReturn(creditNoteId);
        when(note.getCreditNoteNumber()).thenReturn("CN/2026-27/000001");
        when(note.getIssueDate()).thenReturn(LocalDate.of(2026, 12, 20));
        when(note.getIssuedBy()).thenReturn(issuer);
        when(note.getStatus()).thenReturn("ISSUED");
        when(note.getTaxableTotal()).thenReturn(new BigDecimal(taxable));
        when(note.getCgstTotal()).thenReturn(new BigDecimal(cgst));
        when(note.getSgstTotal()).thenReturn(new BigDecimal(sgst));
        when(note.getIgstTotal()).thenReturn(new BigDecimal(igst));
        when(note.getGrandTotal()).thenReturn(new BigDecimal(grandTotal));

        return note;
    }

    private List<AddJournalLineRequest> captureLines(int expectedCount) {
        ArgumentCaptor<AddJournalLineRequest> captor =
                ArgumentCaptor.forClass(AddJournalLineRequest.class);

        verify(journalService, times(expectedCount))
                .addLine(eq(journalId), captor.capture());

        return captor.getAllValues();
    }

    private void assertLine(
            AddJournalLineRequest line,
            String accountCode,
            String debit,
            String credit
    ) {
        assertEquals(accounts.get(accountCode).getId(), line.accountId());
        assertMoney(debit, line.debitAmount());
        assertMoney(credit, line.creditAmount());
    }

    private void assertBalanced(List<AddJournalLineRequest> lines) {
        BigDecimal debits = lines.stream()
                .map(AddJournalLineRequest::debitAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal credits = lines.stream()
                .map(AddJournalLineRequest::creditAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertMoney(debits.toPlainString(), credits);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but was " + actual
        );
    }
}
