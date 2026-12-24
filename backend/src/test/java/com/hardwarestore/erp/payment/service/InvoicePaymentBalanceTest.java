package com.hardwarestore.erp.payment.service;

import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.payment.dto.InvoiceBalanceResponse;
import com.hardwarestore.erp.payment.dto.PaymentRequest;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class InvoicePaymentBalanceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private CreditNoteApplicationRepository creditNoteApplicationRepository;

    @Mock
    private InvoicePaymentRepository paymentRepository;

    @Mock
    private PaymentAllocationRepository allocationRepository;

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PaymentAccountingService paymentAccountingService;

    @InjectMocks
    private InvoicePaymentService service;

    private UUID invoiceId;
    private Invoice invoice;

    @BeforeEach
    void setUp() {
        invoiceId = UUID.randomUUID();

        invoice = mock(Invoice.class);
        lenient().when(invoice.getGrandTotal()).thenReturn(new BigDecimal("500.00"));
        lenient().when(invoice.getDocumentStatus()).thenReturn("ISSUED");
        lenient().when(invoice.getInvoiceNumber()).thenReturn("INV-TEST-001");

        lenient().when(invoiceRepository.findById(invoiceId))
                .thenReturn(Optional.of(invoice));

        lenient().when(paymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(allocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(
                creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId)
        ).thenReturn(BigDecimal.ZERO);

        lenient().when(invoiceRepository.findByIdForUpdate(invoiceId))
                .thenReturn(Optional.of(invoice));
    }

    @Test
    void returnsUnpaidBalanceWhenNoPaymentsExist() {
        InvoiceBalanceResponse result = service.getBalance(invoiceId);

        assertEquals("UNPAID", result.paymentStatus());
        assertMoney("500.00", result.invoiceTotal());
        assertMoney("0.00", result.amountPaid());
        assertMoney("500.00", result.outstanding());
        assertMoney("0.00", result.amountCredited());
    }

    @Test
    void combinesLegacyPaymentsAndReceiptAllocations() {
        when(paymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("200.00"));

        when(allocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("150.00"));

        InvoiceBalanceResponse result = service.getBalance(invoiceId);

        assertEquals("PARTIALLY_PAID", result.paymentStatus());
        assertMoney("500.00", result.invoiceTotal());
        assertMoney("350.00", result.amountPaid());
        assertMoney("150.00", result.outstanding());
    }

    @Test
    void returnsPaidWhenCombinedPaymentsEqualInvoiceTotal() {
        when(paymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("200.00"));

        when(allocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("300.00"));

        InvoiceBalanceResponse result = service.getBalance(invoiceId);

        assertEquals("PAID", result.paymentStatus());
        assertMoney("500.00", result.amountPaid());
        assertMoney("0.00", result.outstanding());
        assertMoney("0.00", result.amountCredited());
    }

    @Test
    void throwsWhenInvoiceDoesNotExist() {
        UUID missingId = UUID.randomUUID();

        when(invoiceRepository.findById(missingId))
                .thenReturn(Optional.empty());

        assertThrows(
                RuntimeException.class,
                () -> service.getBalance(missingId)
        );
    }

    @Test
    void subtractsCreditNoteApplicationsSeparatelyFromCashPayments() {
        when(paymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("200.00"));

        when(allocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("100.00"));

        when(creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("150.00"));

        InvoiceBalanceResponse result = service.getBalance(invoiceId);

        assertEquals("PARTIALLY_PAID", result.paymentStatus());
        assertMoney("300.00", result.amountPaid());
        assertMoney("150.00", result.amountCredited());
        assertMoney("50.00", result.outstanding());
    }

    @Test
    void postsAccountingAfterSuccessfulDirectInvoicePayment() {
        UUID userId = UUID.randomUUID();
        AppUser user = mock(AppUser.class);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(paymentRepository.saveAndFlush(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PaymentRequest request = new PaymentRequest(
                new BigDecimal("100.00"),
                "CASH",
                null,
                null
        );

        service.recordPayment(invoiceId, request, userId.toString());

        verify(paymentRepository).saveAndFlush(any());
        verify(paymentAccountingService).postInvoicePayment(any());
    }

    @Test
    void rejectsCashPaymentAboveBalanceAfterCreditApplications() {
        lenient().when(
                creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId)
        ).thenReturn(new BigDecimal("450.00"));

        PaymentRequest request = new PaymentRequest(
                new BigDecimal("100.00"),
                "CASH",
                null,
                null
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.recordPayment(invoiceId, request, UUID.randomUUID().toString())
        );
        verify(paymentAccountingService, never()).postInvoicePayment(any());
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but got " + actual
        );
    }
}