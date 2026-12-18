package com.hardwarestore.erp.report.ar.service;

import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.report.ar.dto.ArAgingResponse;
import com.hardwarestore.erp.report.ar.dto.CustomerStatementResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ArReportServiceTest {

    @Mock
    private EntityManager entityManager;

    @Mock
    private TypedQuery<Invoice> invoiceQuery;

    @Mock
    private TypedQuery<BigDecimal> amountQuery;

    private ArReportService service;

    private UUID customerId;
    private UUID invoiceId;

    private Customer customer;
    private Invoice invoice;

    private final ZoneId indiaZone = ZoneId.of("Asia/Kolkata");

    @BeforeEach
    void setUp() {
        service = new ArReportService(entityManager);

        customerId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();

        customer = mock(Customer.class);
        lenient().when(customer.getId()).thenReturn(customerId);
        lenient().when(customer.getName()).thenReturn("Test Customer");

        invoice = mock(Invoice.class);
        lenient().when(invoice.getId()).thenReturn(invoiceId);
        lenient().when(invoice.getInvoiceNumber()).thenReturn("INV-TEST-001");
        lenient().when(invoice.getDocumentStatus()).thenReturn("ISSUED");
        lenient().when(invoice.getCustomer()).thenReturn(customer);
        lenient().when(invoice.getCustomerNameSnapshot())
                .thenReturn("Test Customer");
        lenient().when(invoice.getGrandTotal())
                .thenReturn(new BigDecimal("1000.00"));
        lenient().when(invoice.getInvoiceDate())
                .thenReturn(Instant.parse("2026-12-01T00:00:00Z"));
        lenient().when(invoice.getDueDate())
                .thenReturn(LocalDate.now(indiaZone).plusDays(10));

        lenient().when(entityManager.createQuery(
                anyString(), eq(Invoice.class)
        )).thenReturn(invoiceQuery);

        lenient().when(invoiceQuery.setParameter(anyString(), any()))
                .thenReturn(invoiceQuery);

        lenient().when(amountQuery.setParameter(anyString(), any()))
                .thenReturn(amountQuery);

        lenient().when(entityManager.createQuery(
                anyString(), eq(BigDecimal.class)
        )).thenReturn(amountQuery);
    }

    @Test
    void customerStatementSeparatesCashAndCreditApplications() {
        when(entityManager.find(Customer.class, customerId))
                .thenReturn(customer);

        when(invoiceQuery.getResultList()).thenReturn(List.of(invoice));

        stubAmounts(
                new BigDecimal("200.00"),
                new BigDecimal("100.00"),
                new BigDecimal("150.00")
        );

        CustomerStatementResponse response =
                service.getCustomerStatement(customerId);

        assertEquals(0, new BigDecimal("1000.00")
                .compareTo(response.totalInvoiced()));
        assertEquals(0, new BigDecimal("300.00")
                .compareTo(response.totalPaid()));
        assertEquals(0, new BigDecimal("150.00")
                .compareTo(response.totalCredited()));
        assertEquals(0, new BigDecimal("550.00")
                .compareTo(response.outstanding()));

        assertEquals(1, response.invoices().size());

        CustomerStatementResponse.StatementLine line =
                response.invoices().get(0);

        assertEquals(0, new BigDecimal("300.00")
                .compareTo(line.amountPaid()));
        assertEquals(0, new BigDecimal("150.00")
                .compareTo(line.amountCredited()));
        assertEquals(0, new BigDecimal("550.00")
                .compareTo(line.outstanding()));
    }

    @Test
    void customerStatementReportsZeroOutstandingWhenFullySettledByCredit() {
        when(entityManager.find(Customer.class, customerId))
                .thenReturn(customer);

        when(invoiceQuery.getResultList()).thenReturn(List.of(invoice));

        stubAmounts(
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("1000.00")
        );

        CustomerStatementResponse response =
                service.getCustomerStatement(customerId);

        assertEquals(0, new BigDecimal("1000.00")
                .compareTo(response.totalCredited()));
        assertEquals(0, BigDecimal.ZERO.compareTo(response.outstanding()));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                response.invoices().get(0).outstanding()
        ));
    }

    @Test
    void customerStatementDoesNotAllowNegativeOutstanding() {
        when(entityManager.find(Customer.class, customerId))
                .thenReturn(customer);

        when(invoiceQuery.getResultList()).thenReturn(List.of(invoice));

        stubAmounts(
                new BigDecimal("800.00"),
                new BigDecimal("300.00"),
                BigDecimal.ZERO
        );

        CustomerStatementResponse response =
                service.getCustomerStatement(customerId);

        assertEquals(0, BigDecimal.ZERO.compareTo(response.outstanding()));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                response.invoices().get(0).outstanding()
        ));
    }

    @Test
    void customerStatementRejectsUnknownCustomer() {
        when(entityManager.find(Customer.class, customerId))
                .thenReturn(null);

        assertThrows(
                jakarta.persistence.EntityNotFoundException.class,
                () -> service.getCustomerStatement(customerId)
        );
    }

    @Test
    void agingSubtractsCreditApplicationsBeforeAssigningBucket() {
        LocalDate today = LocalDate.now(indiaZone);

        when(invoiceQuery.getResultList()).thenReturn(List.of(invoice));

        when(invoice.getDueDate()).thenReturn(today.minusDays(20));

        stubAmounts(
                new BigDecimal("200.00"),
                new BigDecimal("100.00"),
                new BigDecimal("150.00")
        );

        ArAgingResponse response = service.getAging();

        assertEquals(0, new BigDecimal("550.00")
                .compareTo(response.totalOutstanding()));
        assertEquals(0, new BigDecimal("550.00")
                .compareTo(response.days1To30()));
        assertEquals(0, BigDecimal.ZERO.compareTo(response.current()));
        assertEquals(1, response.customers().size());

        assertEquals(0, new BigDecimal("550.00")
                .compareTo(response.customers().get(0).outstanding()));
    }

    @Test
    void agingExcludesInvoiceFullySettledByCreditApplications() {
        when(invoiceQuery.getResultList()).thenReturn(List.of(invoice));

        stubAmounts(
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("1000.00")
        );

        ArAgingResponse response = service.getAging();

        assertEquals(0, BigDecimal.ZERO.compareTo(response.totalOutstanding()));
        assertTrue(response.customers().isEmpty());
    }

    private void stubAmounts(
            BigDecimal legacyPaid,
            BigDecimal allocated,
            BigDecimal credited
    ) {
        when(amountQuery.getSingleResult())
                .thenReturn(legacyPaid, allocated, credited);
    }
}
