package com.hardwarestore.erp.invoice.service;

import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.dto.ReverseJournalRequest;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.invoice.entity.Invoice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceAccountingServiceTest {

    @Mock
    private ShopSettingsRepository shopSettingsRepository;

    @Mock
    private ChartOfAccountRepository chartOfAccountRepository;

    @Mock
    private JournalEntryService journalEntryService;

    @Mock
    private JournalEntryRepository journalEntryRepository;

    @Mock
    private ShopSettings settings;

    @Mock
    private Invoice invoice;

    @Mock
    private AppUser user;

    private InvoiceAccountingService service;

    private UUID invoiceId;
    private UUID userId;
    private UUID journalId;

    @BeforeEach
    void setUp() {
        service = new InvoiceAccountingService(
                shopSettingsRepository,
                chartOfAccountRepository,
                journalEntryService,
                journalEntryRepository
        );

        invoiceId = UUID.randomUUID();
        userId = UUID.randomUUID();
        journalId = UUID.randomUUID();

        lenient().when(shopSettingsRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(settings));

        when(invoice.getId()).thenReturn(invoiceId);
    }

    @Test
    void doesNotCreateJournalWhenAccountingIsDisabled() {
        when(settings.isAccountingEnabled()).thenReturn(false);

        service.postInvoice(invoice);

        verifyNoInteractions(chartOfAccountRepository);
        verifyNoInteractions(journalEntryService);
    }

    @Test
    void doesNotCreateJournalForInvoiceBeforeGoLiveDate() {
        when(invoice.getInvoiceDate())
                .thenReturn(Instant.parse("2026-12-21T06:30:00Z"));
        when(settings.isAccountingEnabled()).thenReturn(true);
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 12, 22));

        service.postInvoice(invoice);

        verifyNoInteractions(chartOfAccountRepository);
        verifyNoInteractions(journalEntryService);
    }

    @Test
    void createsAndPostsBalancedIntraStateInvoiceJournal() {
        when(invoice.getInvoiceDate())
                .thenReturn(Instant.parse("2026-12-21T06:30:00Z"));
        stubInvoiceCreator();
        when(settings.isAccountingEnabled()).thenReturn(true);
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 12, 1));

        when(invoice.getGrandTotal()).thenReturn(new BigDecimal("118.00"));
        when(invoice.getTaxableTotal()).thenReturn(new BigDecimal("100.00"));
        when(invoice.getCgstTotal()).thenReturn(new BigDecimal("9.00"));
        when(invoice.getSgstTotal()).thenReturn(new BigDecimal("9.00"));
        when(invoice.getIgstTotal()).thenReturn(new BigDecimal("0.00"));

        stubAccount("1100");
        stubAccount("4000");
        stubAccount("2200");
        stubAccount("2210");

        JournalEntryResponse journal = mock(JournalEntryResponse.class);
        when(journal.id()).thenReturn(journalId);

        when(journalEntryService.createDraft(
                any(CreateJournalRequest.class),
                eq(userId)
        )).thenReturn(journal);

        service.postInvoice(invoice);

        ArgumentCaptor<CreateJournalRequest> requestCaptor =
                ArgumentCaptor.forClass(CreateJournalRequest.class);

        verify(journalEntryService).createDraft(
                requestCaptor.capture(),
                eq(userId)
        );

        CreateJournalRequest request = requestCaptor.getValue();

        assertEquals(LocalDate.of(2026, 12, 21), request.journalDate());
        assertEquals("CUSTOMER_INVOICE", request.sourceType());
        assertEquals(invoiceId, request.sourceId());

        verify(journalEntryService, times(4))
                .addLine(eq(journalId), any());

        verify(journalEntryService).post(journalId, userId);
        verify(chartOfAccountRepository, never())
                .findByAccountCode("2220");
    }

    @Test
    void createsOnlyIgstTaxLineForInterStateInvoice() {
        when(invoice.getInvoiceDate())
                .thenReturn(Instant.parse("2026-12-21T06:30:00Z"));
        stubInvoiceCreator();
        when(settings.isAccountingEnabled()).thenReturn(true);
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 12, 1));

        when(invoice.getGrandTotal()).thenReturn(new BigDecimal("118.00"));
        when(invoice.getTaxableTotal()).thenReturn(new BigDecimal("100.00"));
        when(invoice.getCgstTotal()).thenReturn(new BigDecimal("0.00"));
        when(invoice.getSgstTotal()).thenReturn(new BigDecimal("0.00"));
        when(invoice.getIgstTotal()).thenReturn(new BigDecimal("18.00"));

        stubAccount("1100");
        stubAccount("4000");
        stubAccount("2220");

        JournalEntryResponse journal = mock(JournalEntryResponse.class);
        when(journal.id()).thenReturn(journalId);

        when(journalEntryService.createDraft(
                any(CreateJournalRequest.class),
                eq(userId)
        )).thenReturn(journal);

        service.postInvoice(invoice);

        verify(journalEntryService, times(3))
                .addLine(eq(journalId), any());

        verify(chartOfAccountRepository, never())
                .findByAccountCode("2200");
        verify(chartOfAccountRepository, never())
                .findByAccountCode("2210");

        verify(journalEntryService).post(journalId, userId);
    }

    @Test
    void failsWhenRequiredRevenueAccountIsMissing() {
        when(invoice.getInvoiceDate())
                .thenReturn(Instant.parse("2026-12-21T06:30:00Z"));
        when(invoice.getCreatedBy()).thenReturn(user);
        when(user.getId()).thenReturn(userId);

        when(settings.isAccountingEnabled()).thenReturn(true);
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 12, 1));

        when(invoice.getGrandTotal()).thenReturn(new BigDecimal("118.00"));
        when(invoice.getTaxableTotal()).thenReturn(new BigDecimal("100.00"));

        ChartOfAccount receivable = mock(ChartOfAccount.class);
        when(receivable.isActive()).thenReturn(true);

        when(chartOfAccountRepository.findByAccountCode("1100"))
                .thenReturn(Optional.of(receivable));

        when(chartOfAccountRepository.findByAccountCode("4000"))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.postInvoice(invoice)
        );

        verify(journalEntryService, never())
                .createDraft(any(), any());
    }

    @Test
    void doesNotCreateReversalWhenInvoiceJournalDoesNotExist() {
        when(journalEntryRepository.findBySourceTypeAndSourceId(
                "CUSTOMER_INVOICE", invoiceId
        )).thenReturn(Optional.empty());

        service.reverseInvoice(invoice, userId);

        verifyNoInteractions(journalEntryService);
    }

    @Test
    void reversesAndPostsExistingInvoiceJournal() {
        JournalEntry original = mock(JournalEntry.class);
        when(original.getId()).thenReturn(UUID.randomUUID());

        when(invoice.getInvoiceNumber()).thenReturn("INV/2026-27/000001");
        when(journalEntryRepository.findBySourceTypeAndSourceId(
                "CUSTOMER_INVOICE", invoiceId
        )).thenReturn(Optional.of(original));

        JournalEntryResponse reversal = mock(JournalEntryResponse.class);
        when(reversal.id()).thenReturn(journalId);

        when(journalEntryService.reverse(
                eq(original.getId()),
                any(ReverseJournalRequest.class),
                eq(userId)
        )).thenReturn(reversal);

        service.reverseInvoice(invoice, userId);

        ArgumentCaptor<ReverseJournalRequest> requestCaptor =
                ArgumentCaptor.forClass(ReverseJournalRequest.class);

        verify(journalEntryService).reverse(
                eq(original.getId()),
                requestCaptor.capture(),
                eq(userId)
        );

        ReverseJournalRequest request = requestCaptor.getValue();

        assertEquals(
                LocalDate.now(ZoneId.of("Asia/Kolkata")),
                request.reversalDate()
        );
        assertEquals(
                "Void customer invoice INV/2026-27/000001",
                request.description()
        );

        verify(journalEntryService).post(journalId, userId);
    }

    @Test
    void doesNotPostReversalWhenReversalCreationFails() {
        JournalEntry original = mock(JournalEntry.class);
        when(original.getId()).thenReturn(UUID.randomUUID());

        when(invoice.getInvoiceNumber()).thenReturn("INV/2026-27/000001");
        when(journalEntryRepository.findBySourceTypeAndSourceId(
                "CUSTOMER_INVOICE", invoiceId
        )).thenReturn(Optional.of(original));

        when(journalEntryService.reverse(
                eq(original.getId()),
                any(ReverseJournalRequest.class),
                eq(userId)
        )).thenThrow(new IllegalStateException("Reversal failed"));

        assertThrows(
                IllegalStateException.class,
                () -> service.reverseInvoice(invoice, userId)
        );

        verify(journalEntryService, never()).post(any(), any());
    }

    private void stubInvoiceCreator() {
        when(invoice.getCreatedBy()).thenReturn(user);
        when(user.getId()).thenReturn(userId);
        when(invoice.getInvoiceNumber()).thenReturn("INV/2026-27/000001");
    }

    private void stubAccount(String code) {
        ChartOfAccount account = mock(ChartOfAccount.class);

        when(account.isActive()).thenReturn(true);
        when(account.getId()).thenReturn(UUID.randomUUID());

        when(chartOfAccountRepository.findByAccountCode(code))
                .thenReturn(Optional.of(account));
    }
}
