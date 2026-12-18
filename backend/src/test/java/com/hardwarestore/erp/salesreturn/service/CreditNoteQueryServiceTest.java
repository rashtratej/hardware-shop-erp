package com.hardwarestore.erp.salesreturn.service;

import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.entity.InvoiceLine;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteBalanceResponse;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import com.hardwarestore.erp.salesreturn.entity.CreditNoteLine;
import com.hardwarestore.erp.salesreturn.entity.SalesReturn;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteLineRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CreditNoteQueryServiceTest {

    @Mock
    private CreditNoteRepository creditNoteRepository;

    @Mock
    private CreditNoteLineRepository creditNoteLineRepository;

    @Mock
    private CreditNoteSettlementService settlementService;

    @InjectMocks
    private CreditNoteQueryService service;

    private UUID creditNoteId;
    private UUID customerId;
    private UUID invoiceId;
    private UUID salesReturnId;
    private UUID lineId;
    private UUID invoiceLineId;
    private UUID productId;

    private CreditNote note;
    private CreditNoteLine line;

    @BeforeEach
    void setUp() {
        creditNoteId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();
        salesReturnId = UUID.randomUUID();
        lineId = UUID.randomUUID();
        invoiceLineId = UUID.randomUUID();
        productId = UUID.randomUUID();

        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(customerId);

        Invoice invoice = mock(Invoice.class);
        when(invoice.getId()).thenReturn(invoiceId);
        when(invoice.getInvoiceNumber()).thenReturn("INV-TEST-001");

        SalesReturn salesReturn = mock(SalesReturn.class);
        when(salesReturn.getId()).thenReturn(salesReturnId);
        when(salesReturn.getReturnNumber()).thenReturn("SR/2026-27/000001");

        note = mock(CreditNote.class);
        when(note.getId()).thenReturn(creditNoteId);
        when(note.getCreditNoteNumber()).thenReturn("CN/2026-27/000001");
        when(note.getFinancialYear()).thenReturn("2026-2027");
        when(note.getSalesReturn()).thenReturn(salesReturn);
        when(note.getInvoice()).thenReturn(invoice);
        when(note.getCustomer()).thenReturn(customer);
        when(note.getStatus()).thenReturn("ISSUED");
        when(note.getIssueDate()).thenReturn(LocalDate.of(2026, 12, 18));
        when(note.getCustomerNameSnapshot()).thenReturn("Test Customer");
        when(note.getSellerNameSnapshot()).thenReturn("Test Seller");
        when(note.getSellerAddressSnapshot()).thenReturn("Seller Address");
        when(note.getSellerStateCodeSnapshot()).thenReturn("19");
        when(note.getCustomerAddressSnapshot()).thenReturn("Customer Address");
        when(note.getPlaceOfSupplyStateCode()).thenReturn("19");
        when(note.getSubtotal()).thenReturn(new BigDecimal("100.00"));
        when(note.getDiscountTotal()).thenReturn(new BigDecimal("0.00"));
        when(note.getTaxableTotal()).thenReturn(new BigDecimal("100.00"));
        when(note.getCgstTotal()).thenReturn(new BigDecimal("9.00"));
        when(note.getSgstTotal()).thenReturn(new BigDecimal("9.00"));
        when(note.getIgstTotal()).thenReturn(new BigDecimal("0.00"));
        when(note.getGrandTotal()).thenReturn(new BigDecimal("118.00"));
        when(note.getReason()).thenReturn("Customer return");

        Product product = mock(Product.class);
        when(product.getId()).thenReturn(productId);

        InvoiceLine invoiceLine = mock(InvoiceLine.class);
        when(invoiceLine.getId()).thenReturn(invoiceLineId);

        line = mock(CreditNoteLine.class);
        when(line.getId()).thenReturn(lineId);
        when(line.getInvoiceLine()).thenReturn(invoiceLine);
        when(line.getProduct()).thenReturn(product);
        when(line.getSkuSnapshot()).thenReturn("TEST-SKU");
        when(line.getProductNameSnapshot()).thenReturn("Test Product");
        when(line.getHsnCodeSnapshot()).thenReturn("123456");
        when(line.getUomCodeSnapshot()).thenReturn("PCS");
        when(line.getQuantity()).thenReturn(new BigDecimal("1.000"));
        when(line.getUnitSalePrice()).thenReturn(new BigDecimal("100.00"));
        when(line.getDiscountAmount()).thenReturn(new BigDecimal("0.00"));
        when(line.getTaxableValue()).thenReturn(new BigDecimal("100.00"));
        when(line.getGstRateSnapshot()).thenReturn(new BigDecimal("18.00"));
        when(line.getCgstAmount()).thenReturn(new BigDecimal("9.00"));
        when(line.getSgstAmount()).thenReturn(new BigDecimal("9.00"));
        when(line.getIgstAmount()).thenReturn(new BigDecimal("0.00"));
        when(line.getLineTotal()).thenReturn(new BigDecimal("118.00"));
    }

    @Test
    void returnsCreditNotesInRepositoryOrder() {
        when(creditNoteRepository.findAllByOrderByIssueDateDesc())
                .thenReturn(List.of(note));

        when(creditNoteLineRepository
                .findByCreditNoteIdOrderByCreatedAtAsc(creditNoteId))
                .thenReturn(List.of(line));

        mockBalance();

        var result = service.getCreditNotes();

        assertEquals(1, result.size());
        assertEquals(creditNoteId, result.get(0).id());
        assertEquals("CN/2026-27/000001", result.get(0).creditNoteNumber());
        assertEquals(1, result.get(0).lines().size());
    }

    @Test
    void returnsCreditNoteDetailWithLineAndBalance() {
        when(creditNoteRepository.findById(creditNoteId))
                .thenReturn(Optional.of(note));

        when(creditNoteLineRepository
                .findByCreditNoteIdOrderByCreatedAtAsc(creditNoteId))
                .thenReturn(List.of(line));

        mockBalance();

        var result = service.getCreditNote(creditNoteId);

        assertEquals(creditNoteId, result.id());
        assertEquals(invoiceId, result.invoiceId());
        assertEquals(customerId, result.customerId());
        assertEquals(salesReturnId, result.salesReturnId());
        assertEquals("Test Product", result.lines().get(0).productName());
        assertEquals(productId, result.lines().get(0).productId());
        assertEquals("118.00", result.balance().creditNoteTotal().toPlainString());
        assertEquals("68.00", result.balance().remainingCredit().toPlainString());
    }

    @Test
    void rejectsUnknownCreditNote() {
        when(creditNoteRepository.findById(creditNoteId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.getCreditNote(creditNoteId));
    }

    private void mockBalance() {
        when(settlementService.getBalance(creditNoteId))
                .thenReturn(new CreditNoteBalanceResponse(
                        creditNoteId,
                        "CN/2026-27/000001",
                        customerId,
                        new BigDecimal("118.00"),
                        new BigDecimal("50.00"),
                        BigDecimal.ZERO,
                        new BigDecimal("68.00")));
    }
}