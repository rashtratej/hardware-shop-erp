
package com.hardwarestore.erp.purchase.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.purchase.entity.GoodsReceipt;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import com.hardwarestore.erp.purchase.entity.PurchaseOrderItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoodsReceiptAccountingServiceTest {

    @Mock
    private ShopSettingsRepository settingsRepository;

    @Mock
    private ChartOfAccountRepository accountRepository;

    @Mock
    private JournalEntryService journalService;

    @Mock
    private ShopSettings settings;

    private GoodsReceiptAccountingService service;

    private UUID receiptId;
    private UUID userId;
    private UUID journalId;

    @BeforeEach
    void setUp() {
        service = new GoodsReceiptAccountingService(
                settingsRepository,
                accountRepository,
                journalService
        );

        receiptId = UUID.randomUUID();
        userId = UUID.randomUUID();
        journalId = UUID.randomUUID();

        lenient().when(settingsRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(settings));

        lenient().when(settings.isAccountingEnabled())
                .thenReturn(true);

        lenient().when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 1, 1));

        JournalEntryResponse journal = mock(JournalEntryResponse.class);

        lenient().when(journal.id()).thenReturn(journalId);

        lenient().when(journalService.createDraft(
                any(CreateJournalRequest.class),
                any(UUID.class)
        )).thenReturn(journal);
    }

    @Test
    void skipsJournalWhenAccountingIsDisabled() {
        when(settings.isAccountingEnabled()).thenReturn(false);

        service.postGoodsReceipt(
                receipt(),
                List.of(item("2", "100.00"))
        );

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void skipsReceiptBeforeGoLiveDate() {
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 12, 22));

        service.postGoodsReceipt(
                receipt(LocalDate.of(2026, 12, 21)),
                List.of(item("2", "100.00"))
        );

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void postsInventoryAndGrniJournalWithCorrectValue() {
        stubAccount("1200");
        stubAccount("2100");

        service.postGoodsReceipt(
                receipt(),
                List.of(
                        item("2", "100.00"),
                        item("3", "50.00")
                )
        );

        ArgumentCaptor<CreateJournalRequest> requestCaptor =
                ArgumentCaptor.forClass(CreateJournalRequest.class);

        verify(journalService).createDraft(
                requestCaptor.capture(),
                eq(userId)
        );

        CreateJournalRequest request = requestCaptor.getValue();

        assertEquals(
                LocalDate.of(2026, 12, 22),
                request.journalDate()
        );
        assertEquals("GOODS_RECEIPT", request.sourceType());
        assertEquals(receiptId, request.sourceId());

        ArgumentCaptor<AddJournalLineRequest> lineCaptor =
                ArgumentCaptor.forClass(AddJournalLineRequest.class);

        verify(journalService, times(2))
                .addLine(eq(journalId), lineCaptor.capture());

        List<AddJournalLineRequest> lines =
                lineCaptor.getAllValues();

        assertEquals(
                new BigDecimal("350.00"),
                lines.get(0).debitAmount()
        );
        assertEquals(
                new BigDecimal("0.00"),
                lines.get(0).creditAmount()
        );

        assertEquals(
                new BigDecimal("0.00"),
                lines.get(1).debitAmount()
        );
        assertEquals(
                new BigDecimal("350.00"),
                lines.get(1).creditAmount()
        );

        verify(journalService).post(journalId, userId);
    }

    @Test
    void skipsZeroValueReceipt() {
        service.postGoodsReceipt(
                receipt(),
                List.of(item("2", "0.00"))
        );

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void rejectsMissingGoLiveDateWhenAccountingIsEnabled() {
        when(settings.getAccountingGoLiveDate()).thenReturn(null);

        assertThrows(
                ResourceConflictException.class,
                () -> service.postGoodsReceipt(
                        receipt(),
                        List.of(item("1", "100.00"))
                )
        );

        verifyNoInteractions(journalService);
    }

    @Test
    void rejectsMissingInventoryAccount() {
        when(accountRepository.findByAccountCode("1200"))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.postGoodsReceipt(
                        receipt(),
                        List.of(item("1", "100.00"))
                )
        );

        verify(journalService, never())
                .createDraft(any(), any());
    }

    @Test
    void rejectsInactiveGrniAccount() {
        stubAccount("1200");

        ChartOfAccount grni = mock(ChartOfAccount.class);

        when(grni.isActive()).thenReturn(false);

        when(accountRepository.findByAccountCode("2100"))
                .thenReturn(Optional.of(grni));

        assertThrows(
                ResourceConflictException.class,
                () -> service.postGoodsReceipt(
                        receipt(),
                        List.of(item("1", "100.00"))
                )
        );

        verify(journalService, never())
                .createDraft(any(), any());
    }

    private GoodsReceipt receipt() {
        return receipt(LocalDate.of(2026, 12, 22));
    }

    private GoodsReceipt receipt(LocalDate date) {
        GoodsReceipt receipt = mock(GoodsReceipt.class);

        lenient().when(receipt.getId()).thenReturn(receiptId);
        lenient().when(receipt.getReceiptDate()).thenReturn(date);
        lenient().when(receipt.getReceiptNumber())
                .thenReturn("GR-TEST-001");
        lenient().when(receipt.getReceivedBy()).thenReturn(userId);

        return receipt;
    }

    private GoodsReceiptItem item(
            String quantity,
            String unitCost
    ) {
        PurchaseOrderItem orderItem =
                mock(PurchaseOrderItem.class);

        lenient().when(orderItem.getUnitCost())
                .thenReturn(new BigDecimal(unitCost));

        GoodsReceiptItem item = mock(GoodsReceiptItem.class);

        lenient().when(item.getReceivedQuantity())
                .thenReturn(new BigDecimal(quantity));
        lenient().when(item.getPurchaseOrderItem())
                .thenReturn(orderItem);

        return item;
    }

    private void stubAccount(String code) {
        ChartOfAccount account = mock(ChartOfAccount.class);

        lenient().when(account.getId())
                .thenReturn(UUID.randomUUID());
        lenient().when(account.isActive()).thenReturn(true);

        lenient().when(accountRepository.findByAccountCode(code))
                .thenReturn(Optional.of(account));
    }
}
