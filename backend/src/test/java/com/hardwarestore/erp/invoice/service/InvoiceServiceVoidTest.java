
package com.hardwarestore.erp.invoice.service;

import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.repository.InvoiceLineRepository;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.sales.repository.SalesOrderItemRepository;
import com.hardwarestore.erp.sales.repository.SalesOrderRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceVoidTest {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private InvoiceLineRepository invoiceLineRepository;
    @Mock private SalesOrderRepository salesOrderRepository;
    @Mock private SalesOrderItemRepository salesOrderItemRepository;
    @Mock private AppUserRepository appUserRepository;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private InvoiceNumberService invoiceNumberService;
    @Mock private InvoiceAccountingService invoiceAccountingService;

    @Mock private InvoicePaymentRepository invoicePaymentRepository;
    @Mock private PaymentAllocationRepository paymentAllocationRepository;
    @Mock private CreditNoteApplicationRepository creditNoteApplicationRepository;

    @Mock private Invoice invoice;
    @Mock private AppUser admin;

    private InvoiceService service;
    private UUID invoiceId;
    private UUID adminId;

    @BeforeEach
    void setUp() {
        service = new InvoiceService(
                invoiceRepository,
                invoiceLineRepository,
                salesOrderRepository,
                salesOrderItemRepository,
                appUserRepository,
                warehouseRepository,
                invoiceNumberService,
                invoiceAccountingService,
                invoicePaymentRepository,
                paymentAllocationRepository,
                creditNoteApplicationRepository
        );

        invoiceId = UUID.randomUUID();
        adminId = UUID.randomUUID();

        when(invoiceRepository.findByIdForUpdate(invoiceId))
                .thenReturn(Optional.of(invoice));
        when(appUserRepository.findById(adminId))
                .thenReturn(Optional.of(admin));
    }

    private void configureUnsettledInvoice() {
        when(invoice.getId()).thenReturn(invoiceId);
        when(invoice.getDocumentStatus()).thenReturn("ISSUED");
        when(admin.isActive()).thenReturn(true);

        when(invoicePaymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);
        when(paymentAllocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);
        when(creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);
    }

    @Test
    void voidsIssuedInvoiceAfterAccountingReversal() {
        configureUnsettledInvoice();

        when(invoiceLineRepository.findByInvoiceIdOrderByLineNumber(invoiceId))
                .thenReturn(List.of());

        var response = service.voidInvoice(
                invoiceId, adminId.toString(), "Incorrect customer details");

        verify(invoiceAccountingService).reverseInvoice(invoice, adminId);
        verify(invoice).voidInvoice(admin, "Incorrect customer details");
        verify(invoiceLineRepository)
                .findByInvoiceIdOrderByLineNumber(invoiceId);

        assertNotNull(response);
    }

    @Test
    void rejectsInvoiceWithDirectPayments() {
        configureUnsettledInvoice();

        when(invoicePaymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("10.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.voidInvoice(
                        invoiceId, adminId.toString(), "Incorrect details")
        );

        verifyNoInteractions(invoiceAccountingService);
        verify(invoice, never()).voidInvoice(any(), anyString());
    }

    @Test
    void rejectsInvoiceWithAllocatedCustomerReceipts() {
        configureUnsettledInvoice();

        when(paymentAllocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("10.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.voidInvoice(
                        invoiceId, adminId.toString(), "Incorrect details")
        );

        verifyNoInteractions(invoiceAccountingService);
        verify(invoice, never()).voidInvoice(any(), anyString());
    }

    @Test
    void rejectsInvoiceWithAppliedCreditNotes() {
        configureUnsettledInvoice();

        when(creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("10.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.voidInvoice(
                        invoiceId, adminId.toString(), "Incorrect details")
        );

        verifyNoInteractions(invoiceAccountingService);
        verify(invoice, never()).voidInvoice(any(), anyString());
    }

    @Test
    void rejectsInvoiceThatIsAlreadyVoided() {
        when(invoice.getDocumentStatus()).thenReturn("VOID");
        when(admin.isActive()).thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.voidInvoice(
                        invoiceId, adminId.toString(), "Duplicate attempt")
        );

        verifyNoInteractions(
                invoiceAccountingService,
                invoicePaymentRepository,
                paymentAllocationRepository,
                creditNoteApplicationRepository
        );
        verify(invoice, never()).voidInvoice(any(), anyString());
    }

    @Test
    void rejectsInactiveAdministrator() {
        when(admin.isActive()).thenReturn(false);

        assertThrows(
                ResourceConflictException.class,
                () -> service.voidInvoice(
                        invoiceId, adminId.toString(), "Incorrect details")
        );

        verifyNoInteractions(
                invoiceAccountingService,
                invoicePaymentRepository,
                paymentAllocationRepository,
                creditNoteApplicationRepository
        );
        verify(invoice, never()).voidInvoice(any(), anyString());
    }

    @Test
    void doesNotVoidInvoiceWhenAccountingReversalFails() {
        configureUnsettledInvoice();

        doThrow(new ResourceConflictException("No open accounting period"))
                .when(invoiceAccountingService)
                .reverseInvoice(invoice, adminId);

        assertThrows(
                ResourceConflictException.class,
                () -> service.voidInvoice(
                        invoiceId, adminId.toString(), "Incorrect details")
        );

        verify(invoiceAccountingService).reverseInvoice(invoice, adminId);
        verify(invoice, never()).voidInvoice(any(), anyString());
        verify(invoiceLineRepository, never())
                .findByInvoiceIdOrderByLineNumber(any());
    }

    @Test
    void rejectsBlankVoidReason() {
        when(invoice.getDocumentStatus()).thenReturn("ISSUED");
        when(admin.isActive()).thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.voidInvoice(
                        invoiceId, adminId.toString(), "   ")
        );

        verifyNoInteractions(
                invoiceAccountingService,
                invoicePaymentRepository,
                paymentAllocationRepository,
                creditNoteApplicationRepository
        );
        verify(invoice, never()).voidInvoice(any(), anyString());
    }
}
