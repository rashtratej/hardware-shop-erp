
package com.hardwarestore.erp.payment.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.entity.PaymentMethod;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.accounting.repository.PaymentMethodRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.payment.entity.CustomerPayment;
import com.hardwarestore.erp.payment.entity.InvoicePayment;
import com.hardwarestore.erp.payment.entity.PaymentAllocation;
import com.hardwarestore.erp.payables.entity.SupplierBillPayment;
import com.hardwarestore.erp.payables.entity.SupplierCreditRefund;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentAccountingServiceTest {

    @Mock private ShopSettingsRepository settingsRepository;
    @Mock private PaymentMethodRepository paymentMethodRepository;
    @Mock private ChartOfAccountRepository accountRepository;
    @Mock private JournalEntryRepository journalRepository;
    @Mock private JournalEntryService journalService;

    private PaymentAccountingService service;

    private ShopSettings settings;
    private ChartOfAccount settlement;
    private ChartOfAccount advances;
    private ChartOfAccount receivable;
    private ChartOfAccount payable;
    private UUID creatorId;
    private UUID journalId;

    @BeforeEach
    void setUp() {
        service = new PaymentAccountingService(
                settingsRepository,
                paymentMethodRepository,
                accountRepository,
                journalRepository,
                journalService
        );

        settings = mock(ShopSettings.class);
        lenient().when(settingsRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(settings));
        lenient().when(settings.isAccountingEnabled()).thenReturn(true);
        lenient().when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 1, 1));

        settlement = account("1000");
        advances = account("2300");
        receivable = account("1100");
        payable = account("2000");

        creatorId = UUID.randomUUID();
        journalId = UUID.randomUUID();

        lenient().when(journalService.createDraft(
                        any(CreateJournalRequest.class), any(UUID.class)))
                .thenReturn(new JournalEntryResponse(
                        journalId, null, null, null, null,
                        null, null, null, null, null,
                        null, null, null, null, null, null,
                        BigDecimal.ZERO, BigDecimal.ZERO, List.of()
                ));
    }

    @Test
    void skipsReceiptWhenAccountingIsDisabled() {
        lenient().when(settings.isAccountingEnabled()).thenReturn(false);

        CustomerPayment payment = receipt(
                UUID.randomUUID(), Instant.parse("2026-06-01T10:00:00Z"));

        service.postCustomerReceipt(payment);

        verifyNoInteractions(paymentMethodRepository, accountRepository, journalService);
    }

    @Test
    void skipsReceiptBeforeGoLiveDate() {
        CustomerPayment payment = receipt(
                UUID.randomUUID(), Instant.parse("2025-12-31T10:00:00Z"));

        service.postCustomerReceipt(payment);

        verifyNoInteractions(paymentMethodRepository, accountRepository, journalService);
    }

    @Test
    void postsReceiptToSettlementAndCustomerAdvances() {
        UUID paymentId = UUID.randomUUID();
        CustomerPayment payment = receipt(
                paymentId, Instant.parse("2026-06-01T10:00:00Z"));

        configureSettlement();
        when(accountRepository.findByAccountCode("2300"))
                .thenReturn(Optional.of(advances));

        service.postCustomerReceipt(payment);

        verifyJournal(
                "CUSTOMER_RECEIPT", paymentId,
                settlement, advances,
                new BigDecimal("250.00")
        );
    }

    @Test
    void rejectsRefundInCustomerReceiptWorkflow() {
        CustomerPayment refund = mock(CustomerPayment.class);
        when(refund.getId()).thenReturn(UUID.randomUUID());
        when(refund.getPaymentType()).thenReturn("REFUND");

        assertThrows(
                ResourceConflictException.class,
                () -> service.postCustomerReceipt(refund)
        );

        verifyNoInteractions(journalService);
    }

    @Test
    void postsReceiptAllocationFromCustomerAdvancesToReceivables() {
        UUID allocationId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        CustomerPayment payment = receipt(
                paymentId, Instant.parse("2026-06-01T10:00:00Z"));

        PaymentAllocation allocation = mock(PaymentAllocation.class);
        when(allocation.getId()).thenReturn(allocationId);
        when(allocation.getPayment()).thenReturn(payment);
        when(allocation.getCreatedAt())
                .thenReturn(Instant.parse("2026-06-02T10:00:00Z"));
        when(allocation.getAmount()).thenReturn(new BigDecimal("100.00"));

        var invoice = mock(com.hardwarestore.erp.invoice.entity.Invoice.class);
        when(invoice.getInvoiceNumber()).thenReturn("INV-TEST-001");
        when(allocation.getInvoice()).thenReturn(invoice);

        JournalEntry originalReceipt = mock(JournalEntry.class);
        when(originalReceipt.getStatus()).thenReturn(
                JournalEntry.JournalStatus.POSTED);
        when(journalRepository.findBySourceTypeAndSourceId(
                "CUSTOMER_RECEIPT", paymentId))
                .thenReturn(Optional.of(originalReceipt));

        when(accountRepository.findByAccountCode("2300"))
                .thenReturn(Optional.of(advances));
        when(accountRepository.findByAccountCode("1100"))
                .thenReturn(Optional.of(receivable));

        service.postReceiptAllocation(allocation);

        verifyJournal(
                "CUSTOMER_RECEIPT_ALLOCATION", allocationId,
                advances, receivable,
                new BigDecimal("100.00")
        );
    }

    @Test
    void rejectsAllocationWhenOriginalReceiptJournalIsMissing() {
        UUID paymentId = UUID.randomUUID();

        CustomerPayment payment = receipt(
                paymentId, Instant.parse("2026-06-01T10:00:00Z"));

        PaymentAllocation allocation = mock(PaymentAllocation.class);
        when(allocation.getId()).thenReturn(UUID.randomUUID());
        when(allocation.getPayment()).thenReturn(payment);
        when(allocation.getCreatedAt())
                .thenReturn(Instant.parse("2026-06-02T10:00:00Z"));

        when(journalRepository.findBySourceTypeAndSourceId(
                "CUSTOMER_RECEIPT", paymentId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceConflictException.class,
                () -> service.postReceiptAllocation(allocation)
        );

        verifyNoInteractions(journalService);
    }

    @Test
    void postsDirectInvoicePaymentToSettlementAndReceivables() {
        UUID paymentId = UUID.randomUUID();

        InvoicePayment payment = mock(InvoicePayment.class);
        when(payment.getId()).thenReturn(paymentId);
        when(payment.getReceivedAt())
                .thenReturn(Instant.parse("2026-06-01T10:00:00Z"));
        when(payment.getPaymentMethod()).thenReturn("CASH");
        var receivedBy = user();
        when(payment.getReceivedBy()).thenReturn(receivedBy);

        var invoice = mock(com.hardwarestore.erp.invoice.entity.Invoice.class);
        when(invoice.getInvoiceNumber()).thenReturn("INV-TEST-002");
        when(payment.getInvoice()).thenReturn(invoice);
        when(payment.getAmount()).thenReturn(new BigDecimal("75.00"));

        configureSettlement();
        when(accountRepository.findByAccountCode("1100"))
                .thenReturn(Optional.of(receivable));

        service.postInvoicePayment(payment);

        verifyJournal(
                "INVOICE_PAYMENT", paymentId,
                settlement, receivable,
                new BigDecimal("75.00")
        );
    }

    @Test
    void postsSupplierBillPaymentFromPayablesToSettlementAccount() {
        UUID paymentId = UUID.randomUUID();

        SupplierBillPayment payment = mock(SupplierBillPayment.class);
        when(payment.getId()).thenReturn(paymentId);
        when(payment.getPaidAt())
                .thenReturn(Instant.parse("2026-06-01T10:00:00Z"));
        when(payment.getPaymentMethod()).thenReturn("CASH");
        var recordedBy = user();
        when(payment.getRecordedBy()).thenReturn(recordedBy);
        when(payment.getAmount()).thenReturn(new BigDecimal("125.00"));

        configureSettlement();
        when(accountRepository.findByAccountCode("2000"))
                .thenReturn(Optional.of(payable));

        service.postSupplierBillPayment(payment);

        verifyJournal(
                "SUPPLIER_BILL_PAYMENT",
                paymentId,
                payable,
                settlement,
                new BigDecimal("125.00")
        );
    }

    @Test
    void skipsSupplierBillPaymentBeforeAccountingGoLiveDate() {
        SupplierBillPayment payment = mock(SupplierBillPayment.class);
        when(payment.getId()).thenReturn(UUID.randomUUID());
        when(payment.getPaidAt())
                .thenReturn(Instant.parse("2025-12-31T10:00:00Z"));

        service.postSupplierBillPayment(payment);

        verifyNoInteractions(
                paymentMethodRepository,
                accountRepository,
                journalService
        );
    }

    @Test
    void rejectsSupplierBillPaymentWhenSettlementAccountIsInactive() {
        SupplierBillPayment payment = mock(SupplierBillPayment.class);
        when(payment.getId()).thenReturn(UUID.randomUUID());
        when(payment.getPaidAt())
                .thenReturn(Instant.parse("2026-06-01T10:00:00Z"));
        when(payment.getPaymentMethod()).thenReturn("CASH");

        configureSettlement();
        when(accountRepository.findByAccountCode("2000"))
                .thenReturn(Optional.of(payable));
        when(settlement.isActive()).thenReturn(false);

        assertThrows(
                ResourceConflictException.class,
                () -> service.postSupplierBillPayment(payment)
        );

        verifyNoInteractions(journalService);
    }

    @Test
    void postsSupplierCreditRefundFromSettlementAccountToPayables() {
        UUID refundId = UUID.randomUUID();
        SupplierCreditRefund refund = supplierCreditRefund(
                refundId, Instant.parse("2026-06-01T10:00:00Z"));

        configureSettlement();
        when(accountRepository.findByAccountCode("2000"))
                .thenReturn(Optional.of(payable));

        service.postSupplierCreditRefund(refund);

        verifyJournal(
                "SUPPLIER_CREDIT_REFUND",
                refundId,
                settlement,
                payable,
                new BigDecimal("125.00")
        );
    }

    @Test
    void skipsSupplierCreditRefundWhenAccountingIsDisabled() {
        when(settings.isAccountingEnabled()).thenReturn(false);

        SupplierCreditRefund refund = supplierCreditRefund(
                UUID.randomUUID(),
                Instant.parse("2026-06-01T10:00:00Z"));

        service.postSupplierCreditRefund(refund);

        verifyNoInteractions(
                paymentMethodRepository,
                accountRepository,
                journalService
        );
    }

    @Test
    void skipsSupplierCreditRefundBeforeAccountingGoLiveDate() {
        SupplierCreditRefund refund = supplierCreditRefund(
                UUID.randomUUID(),
                Instant.parse("2025-12-31T10:00:00Z"));

        service.postSupplierCreditRefund(refund);

        verifyNoInteractions(
                paymentMethodRepository,
                accountRepository,
                journalService
        );
    }

    @Test
    void rejectsSupplierCreditRefundWhenSettlementAccountIsInactive() {
        SupplierCreditRefund refund = supplierCreditRefund(
                UUID.randomUUID(),
                Instant.parse("2026-06-01T10:00:00Z"));

        configureSettlement();
        when(settlement.isActive()).thenReturn(false);

        assertThrows(
                ResourceConflictException.class,
                () -> service.postSupplierCreditRefund(refund)
        );

        verifyNoInteractions(journalService);
    }

    private SupplierCreditRefund supplierCreditRefund(
            UUID id,
            Instant refundedAt
    ) {
        SupplierCreditRefund refund = mock(SupplierCreditRefund.class);

        when(refund.getId()).thenReturn(id);
        lenient().when(refund.getRefundedAt()).thenReturn(refundedAt);
        lenient().when(refund.getPaymentMethod()).thenReturn("CASH");
        lenient().when(refund.getAmount())
                .thenReturn(new BigDecimal("125.00"));

        var recordedBy = user();
        lenient().when(refund.getRecordedBy()).thenReturn(recordedBy);

        return refund;
    }

    private CustomerPayment receipt(UUID id, Instant receivedAt) {
        CustomerPayment payment = mock(CustomerPayment.class);
        lenient().when(payment.getId()).thenReturn(id);
        lenient().when(payment.getPaymentType()).thenReturn("RECEIPT");
        lenient().when(payment.getReceivedAt()).thenReturn(receivedAt);
        lenient().when(payment.getPaymentMethod()).thenReturn("CASH");
        var recordedBy = user();
        lenient().when(payment.getRecordedBy()).thenReturn(recordedBy);
        lenient().when(payment.getAmount()).thenReturn(new BigDecimal("250.00"));
        return payment;
    }

    private com.hardwarestore.erp.auth.entity.AppUser user() {
        var user = mock(com.hardwarestore.erp.auth.entity.AppUser.class);
        lenient().when(user.getId()).thenReturn(creatorId);
        return user;
    }

    private ChartOfAccount account(String code) {
        ChartOfAccount account = mock(ChartOfAccount.class);
        lenient().when(account.getId()).thenReturn(UUID.randomUUID());
        lenient().when(account.getAccountCode()).thenReturn(code);
        lenient().when(account.isActive()).thenReturn(true);
        return account;
    }

    private void configureSettlement() {
        PaymentMethod method = mock(PaymentMethod.class);
        when(method.isActive()).thenReturn(true);
        when(method.getSettlementAccount()).thenReturn(settlement);
        when(paymentMethodRepository.findByMethodCode("CASH"))
                .thenReturn(Optional.of(method));
    }

    private void verifyJournal(
            String sourceType,
            UUID sourceId,
            ChartOfAccount debitAccount,
            ChartOfAccount creditAccount,
            BigDecimal amount
    ) {
        ArgumentCaptor<CreateJournalRequest> requestCaptor =
                ArgumentCaptor.forClass(CreateJournalRequest.class);

        verify(journalService).createDraft(
                requestCaptor.capture(), eq(creatorId));

        CreateJournalRequest request = requestCaptor.getValue();
        assertEquals(sourceType, request.sourceType());
        assertEquals(sourceId, request.sourceId());

        ArgumentCaptor<AddJournalLineRequest> lineCaptor =
                ArgumentCaptor.forClass(AddJournalLineRequest.class);

        verify(journalService, times(2)).addLine(
                eq(journalId), lineCaptor.capture());

        List<AddJournalLineRequest> lines = lineCaptor.getAllValues();

        assertEquals(debitAccount.getId(), lines.get(0).accountId());
        assertEquals(0, amount.compareTo(lines.get(0).debitAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(lines.get(0).creditAmount()));

        assertEquals(creditAccount.getId(), lines.get(1).accountId());
        assertEquals(0, BigDecimal.ZERO.compareTo(lines.get(1).debitAmount()));
        assertEquals(0, amount.compareTo(lines.get(1).creditAmount()));

        verify(journalService).post(journalId, creatorId);
    }
}
