package com.hardwarestore.erp.salesreturn.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.entity.InvoiceLine;
import com.hardwarestore.erp.invoice.repository.InvoiceLineRepository;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteLineRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import com.hardwarestore.erp.salesreturn.dto.SalesReturnRequest;
import com.hardwarestore.erp.salesreturn.dto.SalesReturnResponse;
import com.hardwarestore.erp.salesreturn.entity.SalesReturn;
import com.hardwarestore.erp.salesreturn.entity.SalesReturnLine;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import com.hardwarestore.erp.salesreturn.entity.CreditNoteApplication;
import org.springframework.test.util.ReflectionTestUtils;
import com.hardwarestore.erp.salesreturn.repository.SalesReturnLineRepository;
import com.hardwarestore.erp.salesreturn.repository.SalesReturnRepository;
import com.hardwarestore.erp.catalogue.entity.Product;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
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
class SalesReturnServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private InvoiceLineRepository invoiceLineRepository;

    @Mock
    private SalesReturnRepository salesReturnRepository;

    @Mock
    private SalesReturnLineRepository salesReturnLineRepository;

    @Mock
    private SalesReturnNumberService numberService;

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private InvoicePaymentRepository invoicePaymentRepository;

    @Mock
    private PaymentAllocationRepository paymentAllocationRepository;

    @Mock
    private CreditNoteRepository creditNoteRepository;

    @Mock
    private CreditNoteLineRepository creditNoteLineRepository;

    @Mock
    private CreditNoteApplicationRepository creditNoteApplicationRepository;

    @Mock
    private CreditNoteAccountingService creditNoteAccountingService;

    @InjectMocks
    private SalesReturnService service;

    private UUID invoiceId;
    private UUID invoiceLineId;
    private UUID customerId;
    private UUID productId;
    private UUID userId;

    private Invoice invoice;
    private InvoiceLine invoiceLine;
    private Customer customer;
    private Product product;
    private AppUser user;

    private LocalDate today;

    @BeforeEach
    void setUp() {
        invoiceId = UUID.randomUUID();
        invoiceLineId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        productId = UUID.randomUUID();
        userId = UUID.randomUUID();

        today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        customer = mock(Customer.class);
        lenient().when(customer.getId()).thenReturn(customerId);
        lenient().when(customer.getName()).thenReturn("Test Customer");

        invoice = mock(Invoice.class);
        lenient().when(invoice.getId()).thenReturn(invoiceId);
        lenient().when(invoice.getInvoiceNumber()).thenReturn("INV-TEST-001");
        lenient().when(invoice.getDocumentStatus()).thenReturn("ISSUED");
        lenient().when(invoice.getInvoiceDate())
                .thenReturn(today.minusDays(10).atStartOfDay(
                        java.time.ZoneId.of("Asia/Kolkata")).toInstant());
        lenient().when(invoice.getCustomer()).thenReturn(customer);

        product = mock(Product.class);
        lenient().when(product.getId()).thenReturn(productId);

        invoiceLine = mock(InvoiceLine.class);
        lenient().when(invoiceLine.getId()).thenReturn(invoiceLineId);
        lenient().when(invoiceLine.getInvoice()).thenReturn(invoice);
        lenient().when(invoiceLine.getProduct()).thenReturn(product);
        lenient().when(invoiceLine.getSkuSnapshot()).thenReturn("TEST-SKU");
        lenient().when(invoiceLine.getProductNameSnapshot()).thenReturn("Test Product");
        lenient().when(invoiceLine.getHsnCodeSnapshot()).thenReturn("123456");
        lenient().when(invoiceLine.getUomCodeSnapshot()).thenReturn("PCS");
        lenient().when(invoiceLine.getQuantity()).thenReturn(new BigDecimal("2.000"));
        lenient().when(invoiceLine.getUnitSalePrice()).thenReturn(new BigDecimal("100.00"));
        lenient().when(invoiceLine.getDiscountAmount()).thenReturn(new BigDecimal("10.00"));
        lenient().when(invoiceLine.getTaxableValue()).thenReturn(new BigDecimal("190.00"));
        lenient().when(invoiceLine.getGstRateSnapshot()).thenReturn(new BigDecimal("18.00"));
        lenient().when(invoiceLine.getCgstAmount()).thenReturn(new BigDecimal("17.10"));
        lenient().when(invoiceLine.getSgstAmount()).thenReturn(new BigDecimal("17.10"));
        lenient().when(invoiceLine.getIgstAmount()).thenReturn(new BigDecimal("0.00"));
        lenient().when(invoiceLine.getLineTotal()).thenReturn(new BigDecimal("224.20"));
        lenient().when(invoiceLine.getUnitCostSnapshot()).thenReturn(new BigDecimal("70.0000"));

        user = mock(AppUser.class);

        lenient().when(invoice.getGrandTotal())
                .thenReturn(new BigDecimal("224.20"));
        lenient().when(invoice.getSellerNameSnapshot()).thenReturn("Test Seller");
        lenient().when(invoice.getSellerGstinSnapshot()).thenReturn(null);
        lenient().when(invoice.getSellerAddressSnapshot()).thenReturn("Seller Address");
        lenient().when(invoice.getSellerStateCodeSnapshot()).thenReturn("19");
        lenient().when(invoice.getCustomerNameSnapshot()).thenReturn("Test Customer");
        lenient().when(invoice.getCustomerGstinSnapshot()).thenReturn(null);
        lenient().when(invoice.getCustomerAddressSnapshot()).thenReturn("Customer Address");
        lenient().when(invoice.getPlaceOfSupplyStateCode()).thenReturn("19");

        lenient().when(invoicePaymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);
        lenient().when(paymentAllocationRepository.sumAllocatedByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);
        lenient().when(creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(numberService.nextCreditNote(today))
                .thenReturn(new SalesReturnNumberService.NumberedDocument(
                        "2026-27", "CN/2026-27/000001"));

        lenient().when(creditNoteRepository.saveAndFlush(any(CreditNote.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lenient().when(creditNoteLineRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lenient().when(invoiceRepository.findByIdForUpdate(invoiceId))
                .thenReturn(Optional.of(invoice));

        lenient().when(invoiceLineRepository.findByIdInAndInvoiceId(
                anyList(), eq(invoiceId)))
                .thenReturn(List.of(invoiceLine));

        lenient().when(salesReturnLineRepository
                .sumApprovedQuantityByInvoiceLineId(invoiceLineId))
                .thenReturn(BigDecimal.ZERO);

        lenient().when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));

        lenient().when(numberService.nextSalesReturn(today))
                .thenReturn(new SalesReturnNumberService.NumberedDocument(
                        "2026-27", "SR/2026-27/000001"));

        lenient().when(salesReturnRepository.saveAndFlush(any(SalesReturn.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lenient().when(salesReturnLineRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsDraftAndCalculatesProportionalAmounts() {
        SalesReturnResponse response = service.createDraft(
                request(invoiceLineId, "1.000", "RESTOCK"),
                userId.toString()
        );

        assertEquals("DRAFT", response.status());
        assertEquals("SR/2026-27/000001", response.returnNumber());
        assertEquals(invoiceId, response.invoiceId());
        assertEquals(customerId, response.customerId());

        assertMoney("100.00", response.subtotal());
        assertMoney("5.00", response.discountTotal());
        assertMoney("95.00", response.taxableTotal());
        assertMoney("8.55", response.cgstTotal());
        assertMoney("8.55", response.sgstTotal());
        assertMoney("112.10", response.grandTotal());

        assertEquals(1, response.lines().size());
        assertEquals("1.000", response.lines().get(0).quantity().toPlainString());
        assertMoney("112.10", response.lines().get(0).lineTotal());

        verify(salesReturnRepository).saveAndFlush(any(SalesReturn.class));
        verify(salesReturnLineRepository).saveAllAndFlush(anyList());
    }

    @Test
    void preservesThreeDecimalPlacesInPreviouslyReturnedQuantity() {
        when(salesReturnLineRepository
                .sumApprovedQuantityByInvoiceLineId(invoiceLineId))
                .thenReturn(new BigDecimal("0.333"));

        SalesReturnResponse response = service.createDraft(
                request(invoiceLineId, "0.333", "DAMAGED"),
                userId.toString()
        );

        assertEquals(
                "0.333",
                response.lines().get(0).previouslyReturnedQuantity().toPlainString()
        );
    }

    @Test
    void rejectsDuplicateInvoiceLines() {
        SalesReturnRequest request = new SalesReturnRequest(
                invoiceId,
                "Duplicate line test",
                today,
                List.of(
                        line(invoiceLineId, "0.500", "RESTOCK"),
                        line(invoiceLineId, "0.500", "DAMAGED")
                )
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(request, userId.toString())
        );

        verify(invoiceLineRepository, never())
                .findByIdInAndInvoiceId(anyList(), any());
        verify(salesReturnRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsReturnQuantityExceedingOriginalInvoiceQuantity() {
        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request(invoiceLineId, "2.001", "RESTOCK"),
                        userId.toString()
                )
        );

        verify(salesReturnRepository).saveAndFlush(any(SalesReturn.class));
        verify(salesReturnLineRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void rejectsInvoiceThatIsNotIssued() {
        when(invoice.getDocumentStatus()).thenReturn("VOID");

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request(invoiceLineId, "1.000", "RESTOCK"),
                        userId.toString()
                )
        );

        verify(invoiceLineRepository, never())
                .findByIdInAndInvoiceId(anyList(), any());
        verify(salesReturnRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsFutureReturnDate() {
        LocalDate futureDate = today.plusDays(1);

        SalesReturnRequest request = new SalesReturnRequest(
                invoiceId,
                "Future return",
                futureDate,
                List.of(line(invoiceLineId, "1.000", "RESTOCK"))
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(request, userId.toString())
        );

        verify(invoiceLineRepository, never())
                .findByIdInAndInvoiceId(anyList(), any());
    }

    @Test
    void rejectsReturnDateBeforeInvoiceDate() {
        LocalDate beforeInvoice = today.minusDays(11);

        SalesReturnRequest request = new SalesReturnRequest(
                invoiceId,
                "Before invoice",
                beforeInvoice,
                List.of(line(invoiceLineId, "1.000", "RESTOCK"))
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(request, userId.toString())
        );

        verify(invoiceLineRepository, never())
                .findByIdInAndInvoiceId(anyList(), any());
    }

    @Test
    void rejectsInvoiceLineNotBelongingToInvoice() {
        when(invoiceLineRepository.findByIdInAndInvoiceId(
                anyList(), eq(invoiceId)))
                .thenReturn(List.of());

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request(invoiceLineId, "1.000", "RESTOCK"),
                        userId.toString()
                )
        );

        verify(salesReturnRepository, never()).saveAndFlush(any());
    }


    @Test
    void approvesRestockReturnIssuesCreditNoteAndAutoAppliesCredit() {
        SalesReturn salesReturn = draftReturn("1.000", "RESTOCK");
        UUID returnId = salesReturn.getId();

        when(salesReturnRepository.findById(returnId))
                .thenReturn(Optional.of(salesReturn));
        when(salesReturnRepository.findByIdForUpdate(returnId))
                .thenReturn(Optional.of(salesReturn));
        List<SalesReturnLine> lines =
                salesReturnLine(salesReturn, "1.000", "RESTOCK");
        when(salesReturnLineRepository.findBySalesReturnIdOrderByCreatedAtAsc(returnId))
                .thenReturn(lines);

        SalesReturnResponse response = service.approve(returnId, userId.toString());

        assertEquals("APPROVED", response.status());
        assertMoney("112.10", response.grandTotal());

        verify(creditNoteRepository).saveAndFlush(any(CreditNote.class));
        verify(creditNoteLineRepository).saveAllAndFlush(anyList());

        ArgumentCaptor<CreditNoteApplication> applicationCaptor =
                ArgumentCaptor.forClass(CreditNoteApplication.class);
        verify(creditNoteApplicationRepository).saveAndFlush(applicationCaptor.capture());
        assertMoney("112.10", applicationCaptor.getValue().getAmount());

        verify(inventoryService).receiveSalesReturn(
                eq(productId),
                eq(new BigDecimal("1.000")),
                eq(new BigDecimal("70.0000")),
                eq(returnId),
                contains("SR/2026-27/000001"),
                eq(userId.toString())
        );
    }

    @Test
    void capsAutomaticCreditApplicationAtInvoiceOutstanding() {
        SalesReturn salesReturn = draftReturn("1.000", "RESTOCK");
        UUID returnId = salesReturn.getId();

        when(salesReturnRepository.findById(returnId))
                .thenReturn(Optional.of(salesReturn));
        when(salesReturnRepository.findByIdForUpdate(returnId))
                .thenReturn(Optional.of(salesReturn));
        List<SalesReturnLine> lines =
                salesReturnLine(salesReturn, "1.000", "RESTOCK");
        when(salesReturnLineRepository.findBySalesReturnIdOrderByCreatedAtAsc(returnId))
                .thenReturn(lines);
        when(invoicePaymentRepository.sumAmountByInvoiceId(invoiceId))
                .thenReturn(new BigDecimal("200.00"));

        service.approve(returnId, userId.toString());

        ArgumentCaptor<CreditNoteApplication> applicationCaptor =
                ArgumentCaptor.forClass(CreditNoteApplication.class);
        verify(creditNoteApplicationRepository).saveAndFlush(applicationCaptor.capture());

        // Invoice total 224.20 less cash paid 200.00 = 24.20 outstanding.
        assertMoney("24.20", applicationCaptor.getValue().getAmount());
    }

    @Test
    void approvesDamagedReturnWithoutRestockingInventory() {
        SalesReturn salesReturn = draftReturn("1.000", "DAMAGED");
        UUID returnId = salesReturn.getId();

        when(salesReturnRepository.findById(returnId))
                .thenReturn(Optional.of(salesReturn));
        when(salesReturnRepository.findByIdForUpdate(returnId))
                .thenReturn(Optional.of(salesReturn));
        List<SalesReturnLine> lines =
                salesReturnLine(salesReturn, "1.000", "DAMAGED");
        when(salesReturnLineRepository.findBySalesReturnIdOrderByCreatedAtAsc(returnId))
                .thenReturn(lines);

        SalesReturnResponse response = service.approve(returnId, userId.toString());

        assertEquals("APPROVED", response.status());
        verify(creditNoteRepository).saveAndFlush(any(CreditNote.class));
        verify(inventoryService, never()).receiveSalesReturn(
                any(), any(), any(), any(), anyString(), anyString());
    }

    @Test
    void rejectsApprovalWhenPreviouslyApprovedReturnsExhaustRemainingQuantity() {
        SalesReturn salesReturn = draftReturn("1.000", "RESTOCK");
        UUID returnId = salesReturn.getId();

        when(salesReturnRepository.findById(returnId))
                .thenReturn(Optional.of(salesReturn));
        when(salesReturnRepository.findByIdForUpdate(returnId))
                .thenReturn(Optional.of(salesReturn));
        List<SalesReturnLine> lines =
                salesReturnLine(salesReturn, "1.000", "RESTOCK");
        when(salesReturnLineRepository.findBySalesReturnIdOrderByCreatedAtAsc(returnId))
                .thenReturn(lines);
        when(salesReturnLineRepository.sumApprovedQuantityByInvoiceLineId(invoiceLineId))
                .thenReturn(new BigDecimal("1.500"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.approve(returnId, userId.toString())
        );

        assertEquals("DRAFT", salesReturn.getStatus());
        verify(creditNoteRepository, never()).saveAndFlush(any());
        verify(inventoryService, never()).receiveSalesReturn(
                any(), any(), any(), any(), anyString(), anyString());
    }

    private SalesReturn draftReturn(String quantity, String disposition) {
        SalesReturn salesReturn = SalesReturn.create(
                "SR/2026-27/000001",
                invoice,
                "Customer returned goods",
                today,
                user
        );

        ReflectionTestUtils.setField(salesReturn, "id", UUID.randomUUID());

        salesReturn.updateTotals(
                new BigDecimal("100.00"),
                new BigDecimal("5.00"),
                new BigDecimal("95.00"),
                new BigDecimal("8.55"),
                new BigDecimal("8.55"),
                BigDecimal.ZERO.setScale(2),
                new BigDecimal("112.10")
        );

        return salesReturn;
    }

    private List<SalesReturnLine> salesReturnLine(
            SalesReturn salesReturn,
            String quantity,
            String disposition
    ) {
        SalesReturnLine returnLine = SalesReturnLine.create(
                salesReturn,
                invoiceLine,
                new BigDecimal(quantity),
                disposition,
                new BigDecimal("5.00"),
                new BigDecimal("95.00"),
                new BigDecimal("8.55"),
                new BigDecimal("8.55"),
                BigDecimal.ZERO.setScale(2),
                new BigDecimal("112.10")
        );

        return List.of(returnLine);
    }

    private SalesReturnRequest request(
            UUID lineId,
            String quantity,
            String disposition
    ) {
        return new SalesReturnRequest(
                invoiceId,
                "Customer returned goods",
                today,
                List.of(line(lineId, quantity, disposition))
        );
    }

    private SalesReturnRequest.ReturnLineRequest line(
            UUID lineId,
            String quantity,
            String disposition
    ) {
        return new SalesReturnRequest.ReturnLineRequest(
                lineId,
                new BigDecimal(quantity),
                disposition
        );
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual),
                "Expected " + expected + " but got " + actual
        );
    }
}
