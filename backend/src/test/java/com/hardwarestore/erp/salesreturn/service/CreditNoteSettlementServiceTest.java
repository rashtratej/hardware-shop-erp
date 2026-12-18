package com.hardwarestore.erp.salesreturn.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.payment.entity.CustomerPayment;
import com.hardwarestore.erp.payment.repository.CustomerPaymentRepository;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteApplicationRequest;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteRefundRequest;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import com.hardwarestore.erp.salesreturn.entity.CreditNoteApplication;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CreditNoteSettlementServiceTest {

    @Mock
    private CreditNoteRepository creditNoteRepository;
    @Mock
    private InvoiceRepository invoiceRepository;
    @Mock
    private InvoicePaymentRepository invoicePaymentRepository;
    @Mock
    private PaymentAllocationRepository paymentAllocationRepository;
    @Mock
    private CreditNoteApplicationRepository applicationRepository;
    @Mock
    private CustomerPaymentRepository customerPaymentRepository;
    @Mock
    private AppUserRepository userRepository;

    @InjectMocks
    private CreditNoteSettlementService service;

    private UUID creditNoteId;
    private UUID invoiceId;
    private UUID customerId;
    private UUID userId;

    private CreditNote creditNote;
    private Invoice invoice;
    private Customer customer;
    private AppUser user;

    @BeforeEach
    void setUp() {
        creditNoteId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        userId = UUID.randomUUID();

        customer = mock(Customer.class);
        lenient().when(customer.getId()).thenReturn(customerId);

        creditNote = mock(CreditNote.class);
        lenient().when(creditNote.getId()).thenReturn(creditNoteId);
        lenient().when(creditNote.getStatus()).thenReturn("ISSUED");
        lenient().when(creditNote.getCustomer()).thenReturn(customer);
        lenient().when(creditNote.getCreditNoteNumber()).thenReturn("CN/2026-27/000001");
        lenient().when(creditNote.getGrandTotal()).thenReturn(new BigDecimal("500.00"));

        invoice = mock(Invoice.class);
        lenient().when(invoice.getId()).thenReturn(invoiceId);
        lenient().when(invoice.getCustomer()).thenReturn(customer);
        lenient().when(invoice.getDocumentStatus()).thenReturn("ISSUED");
        lenient().when(invoice.getGrandTotal()).thenReturn(new BigDecimal("400.00"));

        user = mock(AppUser.class);

        lenient().when(creditNoteRepository.findByIdForUpdate(creditNoteId))
                .thenReturn(Optional.of(creditNote));

        lenient().when(applicationRepository.sumAppliedByCreditNoteId(creditNoteId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(customerPaymentRepository.sumRefundsByCreditNoteId(creditNoteId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(invoicePaymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(paymentAllocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(applicationRepository.sumAppliedByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(invoiceRepository.findByIdForUpdate(invoiceId))
                .thenReturn(Optional.of(invoice));

        lenient().when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));

        lenient().when(applicationRepository.saveAndFlush(any(CreditNoteApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lenient().when(customerPaymentRepository.saveAndFlush(any(CustomerPayment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lenient().when(creditNoteRepository.findById(creditNoteId))
                .thenReturn(Optional.of(creditNote));
    }

    @Test
    void appliesCreditToSameCustomerInvoice() {
        UUID key = UUID.randomUUID();

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(applicationRepository.sumAppliedByCreditNoteId(creditNoteId))
                .thenReturn(new BigDecimal("200.00"));

        var response = service.applyCredit(
                creditNoteId,
                new CreditNoteApplicationRequest(
                        invoiceId, new BigDecimal("200.00"), key),
                userId.toString());

        assertMoney("500.00", response.creditNoteTotal());
        assertMoney("200.00", response.amountApplied());
        assertMoney("0.00", response.amountRefunded());
        assertMoney("300.00", response.remainingCredit());

        verify(applicationRepository).saveAndFlush(any(CreditNoteApplication.class));
    }

    @Test
    void rejectsApplicationAboveInvoiceOutstanding() {
        UUID key = UUID.randomUUID();

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(invoicePaymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("350.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.applyCredit(
                        creditNoteId,
                        new CreditNoteApplicationRequest(
                                invoiceId, new BigDecimal("100.00"), key),
                        userId.toString()));

        verify(applicationRepository, never())
                .saveAndFlush(any(CreditNoteApplication.class));
    }

    @Test
    void rejectsApplicationAboveAvailableCredit() {
        UUID key = UUID.randomUUID();

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(applicationRepository.sumAppliedByCreditNoteId(creditNoteId))
                .thenReturn(new BigDecimal("450.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.applyCredit(
                        creditNoteId,
                        new CreditNoteApplicationRequest(
                                invoiceId, new BigDecimal("100.00"), key),
                        userId.toString()));

        verify(applicationRepository, never())
                .saveAndFlush(any(CreditNoteApplication.class));
    }

    @Test
    void rejectsApplicationToAnotherCustomerInvoice() {
        UUID key = UUID.randomUUID();
        Customer anotherCustomer = mock(Customer.class);

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(invoice.getCustomer()).thenReturn(anotherCustomer);
        when(anotherCustomer.getId()).thenReturn(UUID.randomUUID());

        assertThrows(
                ResourceConflictException.class,
                () -> service.applyCredit(
                        creditNoteId,
                        new CreditNoteApplicationRequest(
                                invoiceId, new BigDecimal("100.00"), key),
                        userId.toString()));

        verify(applicationRepository, never())
                .saveAndFlush(any(CreditNoteApplication.class));
    }

    @Test
    void returnsExistingApplicationForMatchingRetry() {
        UUID key = UUID.randomUUID();

        CreditNoteApplication existing = mock(CreditNoteApplication.class);
        when(existing.getCreditNote()).thenReturn(creditNote);
        when(existing.getInvoice()).thenReturn(invoice);
        when(existing.getAmount()).thenReturn(new BigDecimal("100.00"));

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existing));

        var response = service.applyCredit(
                creditNoteId,
                new CreditNoteApplicationRequest(
                        invoiceId, new BigDecimal("100.00"), key),
                userId.toString());

        assertMoney("500.00", response.creditNoteTotal());

        verify(applicationRepository, never())
                .saveAndFlush(any(CreditNoteApplication.class));
        verify(invoiceRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void rejectsApplicationIdempotencyKeyWithDifferentDetails() {
        UUID key = UUID.randomUUID();

        CreditNoteApplication existing = mock(CreditNoteApplication.class);
        when(existing.getCreditNote()).thenReturn(creditNote);
        when(existing.getInvoice()).thenReturn(invoice);
        when(existing.getAmount()).thenReturn(new BigDecimal("100.00"));

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existing));

        assertThrows(
                ResourceConflictException.class,
                () -> service.applyCredit(
                        creditNoteId,
                        new CreditNoteApplicationRequest(
                                invoiceId, new BigDecimal("150.00"), key),
                        userId.toString()));
    }

    @Test
    void recordsPartialRefund() {
        UUID key = UUID.randomUUID();

        when(customerPaymentRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(customerPaymentRepository.sumRefundsByCreditNoteId(creditNoteId))
                .thenReturn(new BigDecimal("200.00"));

        var response = service.refund(
                creditNoteId,
                refundRequest("200.00", key),
                userId.toString());

        assertMoney("500.00", response.creditNoteTotal());
        assertMoney("0.00", response.amountApplied());
        assertMoney("200.00", response.amountRefunded());
        assertMoney("300.00", response.remainingCredit());

        verify(customerPaymentRepository).saveAndFlush(any(CustomerPayment.class));
    }

    @Test
    void rejectsRefundAboveRemainingCredit() {
        UUID key = UUID.randomUUID();

        when(customerPaymentRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(applicationRepository.sumAppliedByCreditNoteId(creditNoteId))
                .thenReturn(new BigDecimal("450.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.refund(
                        creditNoteId,
                        refundRequest("100.00", key),
                        userId.toString()));

        verify(customerPaymentRepository, never())
                .saveAndFlush(any(CustomerPayment.class));
    }

    @Test
    void returnsExistingRefundForMatchingRetry() {
        UUID key = UUID.randomUUID();

        CustomerPayment existing = mock(CustomerPayment.class);
        when(existing.getCreditNote()).thenReturn(creditNote);
        when(existing.getPaymentType()).thenReturn("REFUND");
        when(existing.getAmount()).thenReturn(new BigDecimal("100.00"));
        when(existing.getPaymentMethod()).thenReturn("UPI");
        when(existing.getTransactionReference()).thenReturn("REF-001");
        when(existing.getNote()).thenReturn("Test refund");

        when(customerPaymentRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existing));

        var response = service.refund(
                creditNoteId,
                refundRequest("100.00", key),
                userId.toString());

        assertMoney("500.00", response.creditNoteTotal());

        verify(customerPaymentRepository, never())
                .saveAndFlush(any(CustomerPayment.class));
    }

    @Test
    void rejectsRefundIdempotencyKeyWithDifferentDetails() {
        UUID key = UUID.randomUUID();

        CustomerPayment existing = mock(CustomerPayment.class);
        when(existing.getCreditNote()).thenReturn(creditNote);
        when(existing.getPaymentType()).thenReturn("REFUND");
        when(existing.getAmount()).thenReturn(new BigDecimal("100.00"));

        when(customerPaymentRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existing));

        assertThrows(
                ResourceConflictException.class,
                () -> service.refund(
                        creditNoteId,
                        refundRequest("150.00", key),
                        userId.toString()));
    }

    @Test
    void balanceIncludesBothApplicationsAndRefunds() {
        when(applicationRepository.sumAppliedByCreditNoteId(creditNoteId))
                .thenReturn(new BigDecimal("200.00"));

        when(customerPaymentRepository.sumRefundsByCreditNoteId(creditNoteId))
                .thenReturn(new BigDecimal("100.00"));

        var response = service.getBalance(creditNoteId);

        assertMoney("500.00", response.creditNoteTotal());
        assertMoney("200.00", response.amountApplied());
        assertMoney("100.00", response.amountRefunded());
        assertMoney("200.00", response.remainingCredit());
    }

    private CreditNoteRefundRequest refundRequest(String amount, UUID key) {
        return new CreditNoteRefundRequest(
                new BigDecimal(amount),
                "UPI",
                "REF-001",
                null,
                "Test refund",
                key);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but got " + actual);
    }
}