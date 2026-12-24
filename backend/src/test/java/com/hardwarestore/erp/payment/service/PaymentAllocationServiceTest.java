package com.hardwarestore.erp.payment.service;

import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.payment.dto.PaymentAllocationRequest;
import com.hardwarestore.erp.payment.dto.PaymentAllocationResponse;
import com.hardwarestore.erp.payment.entity.CustomerPayment;
import com.hardwarestore.erp.payment.repository.CustomerPaymentRepository;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class PaymentAllocationServiceTest {

    @Mock
    private CustomerPaymentRepository paymentRepository;

    @Mock
    private PaymentAllocationRepository allocationRepository;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private InvoicePaymentRepository invoicePaymentRepository;

    @Mock
    private CreditNoteApplicationRepository creditNoteApplicationRepository;

    @Mock
    private PaymentAccountingService paymentAccountingService;

    @InjectMocks
    private PaymentAllocationService service;

    private UUID paymentId;
    private UUID invoiceId;
    private UUID customerId;

    private Customer customer;
    private CustomerPayment payment;
    private Invoice invoice;

    @BeforeEach
    void setUp() throws Exception {
        paymentId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();
        customerId = UUID.randomUUID();

        customer = mock(Customer.class);
        lenient().when(customer.getId()).thenReturn(customerId);

        payment = mock(CustomerPayment.class);
        lenient().when(payment.getId()).thenReturn(paymentId);
        lenient().when(payment.getPaymentType()).thenReturn("RECEIPT");
        lenient().when(payment.getAmount()).thenReturn(new BigDecimal("200.00"));
        lenient().when(payment.getCustomer()).thenReturn(customer);

        invoice = mock(Invoice.class);
        lenient().when(invoice.getId()).thenReturn(invoiceId);
        lenient().when(invoice.getInvoiceNumber()).thenReturn("INV-001");
        lenient().when(invoice.getDocumentStatus()).thenReturn("ISSUED");
        lenient().when(invoice.getCustomer()).thenReturn(customer);
        lenient().when(invoice.getGrandTotal()).thenReturn(new BigDecimal("150.00"));

        lenient().when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        lenient().when(invoiceRepository.findAllByIdForUpdate(anyList()))
                .thenReturn(List.of(invoice));

        lenient().when(allocationRepository.sumAllocatedByPaymentId(paymentId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(allocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(invoicePaymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(allocationRepository.existsByPaymentIdAndInvoiceId(
                paymentId, invoiceId))
                .thenReturn(false);

        lenient().when(allocationRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lenient().when(
                creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId)
        ).thenReturn(BigDecimal.ZERO);
    }

    @Test
    void allocatesReceiptToInvoice() {
        PaymentAllocationRequest request = request(invoiceId, "100.00");

        List<PaymentAllocationResponse> result =
                service.allocate(paymentId, request);

        assertEquals(1, result.size());
        assertEquals(invoiceId, result.get(0).invoiceId());
        assertEquals("INV-001", result.get(0).invoiceNumber());
        assertEquals(0, new BigDecimal("100.00")
                .compareTo(result.get(0).amount()));

        ArgumentCaptor<List<com.hardwarestore.erp.payment.entity.PaymentAllocation>>
                captor = ArgumentCaptor.forClass(List.class);

        verify(allocationRepository).saveAllAndFlush(captor.capture());
        assertEquals(1, captor.getValue().size());
        verify(paymentAccountingService).postReceiptAllocation(
                captor.getValue().get(0));
    }

    @Test
    void rejectsAllocationExceedingAvailableReceiptBalance() {
        PaymentAllocationRequest request = request(invoiceId, "250.00");

        assertThrows(
                ResourceConflictException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    @Test
    void rejectsAllocationExceedingInvoiceOutstanding() {
        when(invoice.getGrandTotal()).thenReturn(new BigDecimal("80.00"));

        PaymentAllocationRequest request = request(invoiceId, "100.00");

        assertThrows(
                ResourceConflictException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    @Test
    void rejectsInvoiceBelongingToAnotherCustomer() {
        Customer anotherCustomer = mock(Customer.class);
        when(anotherCustomer.getId()).thenReturn(UUID.randomUUID());
        when(invoice.getCustomer()).thenReturn(anotherCustomer);

        PaymentAllocationRequest request = request(invoiceId, "50.00");

        assertThrows(
                ResourceConflictException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    @Test
    void rejectsInvoiceThatIsNotIssued() {
        when(invoice.getDocumentStatus()).thenReturn("DRAFT");

        PaymentAllocationRequest request = request(invoiceId, "50.00");

        assertThrows(
                ResourceConflictException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    @Test
    void rejectsDuplicateInvoiceIdsInRequest() {
        PaymentAllocationRequest request = new PaymentAllocationRequest(
                List.of(
                        new PaymentAllocationRequest.AllocationLine(
                                invoiceId, new BigDecimal("20.00")),
                        new PaymentAllocationRequest.AllocationLine(
                                invoiceId, new BigDecimal("30.00"))
                )
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(invoiceRepository, never()).findAllByIdForUpdate(anyList());
        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    @Test
    void rejectsMissingInvoice() {
        when(invoiceRepository.findAllByIdForUpdate(anyList()))
                .thenReturn(List.of());

        PaymentAllocationRequest request = request(invoiceId, "50.00");

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    @Test
    void rejectsNonReceiptPayment() {
        when(payment.getPaymentType()).thenReturn("REFUND");

        PaymentAllocationRequest request = request(invoiceId, "50.00");

        assertThrows(
                ResourceConflictException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(invoiceRepository, never()).findAllByIdForUpdate(anyList());
        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    @Test
    void rejectsReceiptAlreadyAllocatedToInvoice() {
        when(allocationRepository.existsByPaymentIdAndInvoiceId(
                paymentId, invoiceId))
                .thenReturn(true);

        PaymentAllocationRequest request = request(invoiceId, "50.00");

        assertThrows(
                ResourceConflictException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    @Test
    void rejectsAllocationExceedingBalanceAfterCreditNoteApplications() {
        when(creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("100.00"));

        PaymentAllocationRequest request = request(invoiceId, "60.00");

        assertThrows(
                ResourceConflictException.class,
                () -> service.allocate(paymentId, request)
        );

        verify(allocationRepository, never()).saveAllAndFlush(anyList());
        verify(paymentAccountingService, never()).postReceiptAllocation(any());
    }

    private PaymentAllocationRequest request(
            UUID invoiceId,
            String amount
    ) {
        return new PaymentAllocationRequest(
                List.of(
                        new PaymentAllocationRequest.AllocationLine(
                                invoiceId,
                                new BigDecimal(amount)
                        )
                )
        );
    }
}
