package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillItem;
import com.hardwarestore.erp.payables.repository.SupplierBillItemRepository;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import com.hardwarestore.erp.purchase.entity.PurchaseOrderItem;
import com.hardwarestore.erp.supplier.entity.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupplierBillAccountingServiceTest {

    @Mock
    private ShopSettingsRepository settingsRepository;

    @Mock
    private ChartOfAccountRepository accountRepository;

    @Mock
    private SupplierBillItemRepository billItemRepository;

    @Mock
    private JournalEntryService journalService;

    @Mock
    private ShopSettings settings;

    private SupplierBillAccountingService service;

    private UUID billId;
    private UUID userId;
    private UUID journalId;

    @BeforeEach
    void setUp() {
        service = new SupplierBillAccountingService(
                settingsRepository,
                accountRepository,
                billItemRepository,
                journalService);

        billId = UUID.randomUUID();
        userId = UUID.randomUUID();
        journalId = UUID.randomUUID();

        lenient().when(settingsRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(settings));

        lenient().when(settings.isAccountingEnabled())
                .thenReturn(true);

        lenient().when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 1, 1));

        lenient().when(settings.getStateCode()).thenReturn("19");

        JournalEntryResponse journal = mock(JournalEntryResponse.class);
        lenient().when(journal.id()).thenReturn(journalId);

        lenient().when(journalService.createDraft(
                any(CreateJournalRequest.class),
                any(UUID.class)))
                .thenReturn(journal);
    }

    @Test
    void skipsJournalWhenAccountingIsDisabled() {
        when(settings.isAccountingEnabled()).thenReturn(false);

        service.postSupplierBill(bill(
                "100.00", "18.00", "118.00", "19"));

        verifyNoInteractions(accountRepository, billItemRepository, journalService);
    }

    @Test
    void skipsBillBeforeAccountingGoLiveDate() {
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 12, 22));

        service.postSupplierBill(bill(
                "100.00", "18.00", "118.00", "19",
                LocalDate.of(2026, 12, 21)));

        verifyNoInteractions(accountRepository, billItemRepository, journalService);
    }

    @Test
    void postsBalancedIntraStateBillWithPositivePurchasePriceVariance() {
        SupplierBill bill = bill(
                "110.00", "19.80", "129.80", "19");

        stubAccounts("2100", "2000", "5010", "1300", "1310");

        service.postSupplierBill(bill);

        verifyJournalHeader(bill);

        List<AddJournalLineRequest> lines = captureLines(5);

        assertLine(lines.get(0), "2100", "100.00", "0.00");
        assertLine(lines.get(1), "1300", "9.90", "0.00");
        assertLine(lines.get(2), "1310", "9.90", "0.00");
        assertLine(lines.get(3), "5010", "10.00", "0.00");
        assertLine(lines.get(4), "2000", "0.00", "129.80");

        assertBalanced(lines, new BigDecimal("129.80"),
                new BigDecimal("129.80"));

        verify(journalService).post(journalId, userId);
    }

    @Test
    void postsInterStateBillUsingOnlyIgst() {
        SupplierBill bill = bill(
                "100.00", "18.00", "118.00", "27");

        stubAccounts("2100", "2000", "1320");

        service.postSupplierBill(bill);

        verifyJournalHeader(bill);

        List<AddJournalLineRequest> lines = captureLines(3);

        assertLine(lines.get(0), "2100", "100.00", "0.00");
        assertLine(lines.get(1), "1320", "18.00", "0.00");
        assertLine(lines.get(2), "2000", "0.00", "118.00");

        verify(accountRepository, never()).findByAccountCode("1300");
        verify(accountRepository, never()).findByAccountCode("1310");

        verify(journalService).post(journalId, userId);
    }

    @Test
    void postsNegativePurchasePriceVarianceAsCredit() {
        SupplierBill bill = bill(
                "90.00", "16.20", "106.20", "19");

        stubAccounts("2100", "2000", "5010", "1300", "1310");

        service.postSupplierBill(bill);

        verifyJournalHeader(bill);

        List<AddJournalLineRequest> lines = captureLines(5);

        assertLine(lines.get(0), "2100", "100.00", "0.00");
        assertLine(lines.get(1), "1300", "8.10", "0.00");
        assertLine(lines.get(2), "1310", "8.10", "0.00");
        assertLine(lines.get(3), "2000", "0.00", "106.20");
        assertLine(lines.get(4), "5010", "0.00", "10.00");

        assertBalanced(lines, new BigDecimal("116.20"),
                new BigDecimal("116.20"));

        verify(journalService).post(journalId, userId);
    }

    @Test
    void rejectsTaxableBillWhenGstTreatmentIsMissing() {
        SupplierBill bill = bill(
                "100.00", "18.00", "118.00", null);

        stubAccounts("2100", "2000");

        assertThrows(
                ResourceConflictException.class,
                () -> service.postSupplierBill(bill));

        verify(journalService, never()).createDraft(any(), any());
        verify(journalService, never()).post(any(), any());
    }

    @Test
    void rejectsTaxableBillWhenTreatmentIsNotApplicable() {
        SupplierBill bill = bill(
                "100.00", "18.00", "118.00", "KOL");
        when(bill.getGstTreatment())
                .thenReturn(SupplierBill.GstTreatment.NOT_APPLICABLE);

        stubAccounts("2100", "2000");

        assertThrows(
                ResourceConflictException.class,
                () -> service.postSupplierBill(bill));

        verify(journalService, never()).createDraft(any(), any());
    }

    @Test
    void postsZeroTaxBillWithoutInputGstAccounts() {
        SupplierBill bill = bill(
                "100.00", "0.00", "100.00", "19");

        stubAccounts("2100", "2000");

        service.postSupplierBill(bill);

        verifyJournalHeader(bill);

        List<AddJournalLineRequest> lines = captureLines(2);

        assertLine(lines.get(0), "2100", "100.00", "0.00");
        assertLine(lines.get(1), "2000", "0.00", "100.00");

        verify(accountRepository, never()).findByAccountCode("1300");
        verify(accountRepository, never()).findByAccountCode("1310");
        verify(accountRepository, never()).findByAccountCode("1320");

        verify(journalService).post(journalId, userId);
    }

    @Test
    void rejectsMissingGoLiveDateWhenAccountingIsEnabled() {
        when(settings.getAccountingGoLiveDate()).thenReturn(null);

        assertThrows(
                ResourceConflictException.class,
                () -> service.postSupplierBill(bill(
                        "100.00", "0.00", "100.00", "19")));

        verifyNoInteractions(journalService);
    }

    private SupplierBill bill(
            String taxable,
            String tax,
            String total,
            String supplierState) {
        return bill(
                taxable,
                tax,
                total,
                supplierState,
                LocalDate.of(2026, 12, 22));
    }

    private SupplierBill bill(
            String taxable,
            String tax,
            String total,
            String supplierState,
            LocalDate billDate) {

        Supplier supplier = mock(Supplier.class);
        lenient().when(supplier.getStateCode()).thenReturn(supplierState);

        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(userId);

        SupplierBill bill = mock(SupplierBill.class);

        when(bill.getId()).thenReturn(billId);
        when(bill.getSupplier()).thenReturn(supplier);
        when(bill.getCreatedBy()).thenReturn(user);
        when(bill.getSupplierInvoiceNumber()).thenReturn("SUP-TEST-001");
        when(bill.getBillDate()).thenReturn(billDate);
        when(bill.getSubtotal()).thenReturn(new BigDecimal(taxable));
        when(bill.getTaxTotal()).thenReturn(new BigDecimal(tax));
        when(bill.getGrandTotal()).thenReturn(new BigDecimal(total));

        SupplierBill.GstTreatment treatment;
        if (new BigDecimal(tax).signum() == 0) {
            treatment = SupplierBill.GstTreatment.NOT_APPLICABLE;
        } else if ("19".equals(supplierState)) {
            treatment = SupplierBill.GstTreatment.INTRA_STATE;
        } else if ("27".equals(supplierState)) {
            treatment = SupplierBill.GstTreatment.INTER_STATE;
        } else {
            treatment = null;
        }
        when(bill.getGstTreatment()).thenReturn(treatment);

        SupplierBillItem item = billItem(taxable);

        when(billItemRepository.findBySupplierBillId(billId))
                .thenReturn(List.of(item));

        return bill;
    }

    private SupplierBillItem billItem(String taxable) {
        PurchaseOrderItem purchaseOrderItem =
                mock(PurchaseOrderItem.class);

        when(purchaseOrderItem.getUnitCost())
                .thenReturn(new BigDecimal("100.00"));

        GoodsReceiptItem receiptItem = mock(GoodsReceiptItem.class);
        when(receiptItem.getPurchaseOrderItem())
                .thenReturn(purchaseOrderItem);

        SupplierBillItem item = mock(SupplierBillItem.class);

        when(item.getGoodsReceiptItem()).thenReturn(receiptItem);
        when(item.getBilledQuantity()).thenReturn(new BigDecimal("1.000"));
        when(item.getTaxableAmount()).thenReturn(new BigDecimal(taxable));

        return item;
    }

    private void stubAccounts(String... codes) {
        for (String code : codes) {
            ChartOfAccount account = mock(ChartOfAccount.class);
            UUID id = UUID.randomUUID();

            lenient().when(account.getId()).thenReturn(id);
            lenient().when(account.isActive()).thenReturn(true);

            lenient().when(accountRepository.findByAccountCode(code))
                    .thenReturn(Optional.of(account));

            accountIds.put(code, id);
        }
    }

    private final java.util.Map<String, UUID> accountIds =
            new java.util.HashMap<>();

    private UUID accountId(String code) {
        return accountIds.get(code);
    }

    private void verifyJournalHeader(SupplierBill bill) {
        ArgumentCaptor<CreateJournalRequest> captor =
                ArgumentCaptor.forClass(CreateJournalRequest.class);

        verify(journalService).createDraft(
                captor.capture(),
                eq(userId));

        CreateJournalRequest request = captor.getValue();

        assertEquals(bill.getBillDate(), request.journalDate());
        assertEquals("SUPPLIER_BILL", request.sourceType());
        assertEquals(billId, request.sourceId());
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
            String credit) {

        assertEquals(accountId(accountCode), line.accountId());

        assertEquals(
                0,
                new BigDecimal(debit).compareTo(line.debitAmount()),
                "Unexpected debit for account " + accountCode);

        assertEquals(
                0,
                new BigDecimal(credit).compareTo(line.creditAmount()),
                "Unexpected credit for account " + accountCode);
    }

    private void assertBalanced(
            List<AddJournalLineRequest> lines,
            BigDecimal expectedDebits,
            BigDecimal expectedCredits) {

        BigDecimal debits = lines.stream()
                .map(AddJournalLineRequest::debitAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal credits = lines.stream()
                .map(AddJournalLineRequest::creditAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, expectedDebits.compareTo(debits));
        assertEquals(0, expectedCredits.compareTo(credits));
        assertEquals(0, debits.compareTo(credits),
                "Journal debits and credits must balance.");
    }
}
