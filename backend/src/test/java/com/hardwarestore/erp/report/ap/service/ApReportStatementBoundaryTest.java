package com.hardwarestore.erp.report.ap.service;

import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillPayment;
import com.hardwarestore.erp.payables.entity.SupplierCredit;
import com.hardwarestore.erp.payables.entity.SupplierCreditApplication;
import com.hardwarestore.erp.report.ap.dto.SupplierStatementResponse;
import com.hardwarestore.erp.supplier.entity.Supplier;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ApReportStatementBoundaryTest {

    @Test
    void includesStartAndEndDateTransactionsAndReconcilesBalances() {
        EntityManager entityManager = mock(EntityManager.class);
        ApReportService service = new ApReportService(entityManager);

        UUID supplierId = UUID.randomUUID();
        Supplier supplier = mock(Supplier.class);
        when(supplier.getId()).thenReturn(supplierId);
        when(supplier.getName()).thenReturn("Test Supplier");
        when(entityManager.find(Supplier.class, supplierId))
                .thenReturn(supplier);

        SupplierBill before = bill("100.00", "B-BEFORE",
                LocalDate.of(2026, 11, 1));
        SupplierBill onStart = bill("200.00", "B-START",
                LocalDate.of(2026, 11, 10));
        SupplierBill onEnd = bill("300.00", "B-END",
                LocalDate.of(2026, 11, 20));

        TypedQuery<SupplierBill> billQuery = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(SupplierBill.class)))
                .thenReturn(billQuery);
        when(billQuery.setParameter(anyString(), any()))
                .thenReturn(billQuery);
        when(billQuery.getResultList())
                .thenReturn(List.of(before, onStart, onEnd));

        SupplierBillPayment paymentBefore = payment(
                before, "30.00", "P-BEFORE",
                "2026-11-05T10:00:00Z");
        SupplierBillPayment paymentOnStart = payment(
                onStart, "40.00", "P-START",
                "2026-11-10T10:00:00Z");
        SupplierBillPayment paymentOnEnd = payment(
                onEnd, "50.00", "P-END",
                "2026-11-20T12:00:00Z");

        TypedQuery<SupplierBillPayment> paymentQuery =
                mock(TypedQuery.class);
        when(entityManager.createQuery(
                anyString(), eq(SupplierBillPayment.class)))
                .thenReturn(paymentQuery);
        when(paymentQuery.setParameter(anyString(), any()))
                .thenReturn(paymentQuery);
        when(paymentQuery.getResultList())
                .thenReturn(List.of(
                        paymentBefore, paymentOnStart, paymentOnEnd));

        SupplierCredit credit = mock(SupplierCredit.class);
        when(credit.getCreditNumber()).thenReturn("SCN-001");

        SupplierCreditApplication creditBefore = creditApplication(
                credit, "10.00", "2026-11-05T12:00:00Z");

        SupplierCreditApplication creditOnStart = creditApplication(
                credit, "20.00", "2026-11-10T12:00:00Z");

        SupplierCreditApplication creditOnEnd = creditApplication(
                credit, "30.00", "2026-11-20T12:00:00Z");

        TypedQuery<SupplierCreditApplication> applicationQuery =
                mock(TypedQuery.class);

        when(entityManager.createQuery(
                anyString(), eq(SupplierCreditApplication.class)))
                .thenReturn(applicationQuery);

        when(applicationQuery.setParameter(anyString(), any()))
                .thenReturn(applicationQuery);

        when(applicationQuery.getResultList())
                .thenReturn(List.of(
                        creditBefore, creditOnStart, creditOnEnd));

        SupplierStatementResponse response = service.getSupplierStatement(
                supplierId,
                LocalDate.of(2026, 11, 10),
                LocalDate.of(2026, 11, 20));

        assertMoney("60.00", response.openingBalance());
        assertMoney("500.00", response.totalBilled());
        assertMoney("90.00", response.totalPaid());
        assertMoney("50.00", response.totalCredited());
        assertMoney("420.00", response.closingBalance());

        assertEquals(6, response.transactions().size());

        assertEquals("BILL", response.transactions().get(0).type());
        assertEquals("B-START", response.transactions().get(0).reference());
        assertMoney("260.00", response.transactions().get(0).balance());

        assertEquals("PAYMENT", response.transactions().get(1).type());
        assertEquals("P-START", response.transactions().get(1).reference());
        assertMoney("220.00", response.transactions().get(1).balance());

        assertEquals("CREDIT_APPLIED", response.transactions().get(2).type());
        assertEquals("SCN-001", response.transactions().get(2).reference());
        assertMoney("20.00", response.transactions().get(2).credit());
        assertMoney("200.00", response.transactions().get(2).balance());

        assertEquals("BILL", response.transactions().get(3).type());
        assertEquals("B-END", response.transactions().get(3).reference());
        assertMoney("500.00", response.transactions().get(3).balance());

        assertEquals("PAYMENT", response.transactions().get(4).type());
        assertEquals("P-END", response.transactions().get(4).reference());
        assertMoney("450.00", response.transactions().get(4).balance());

        assertEquals("CREDIT_APPLIED", response.transactions().get(5).type());
        assertEquals("SCN-001", response.transactions().get(5).reference());
        assertMoney("30.00", response.transactions().get(5).credit());
        assertMoney("420.00", response.transactions().get(5).balance());
    }

    private static SupplierCreditApplication creditApplication(
            SupplierCredit credit,
            String amount,
            String appliedAt
    ) {
        SupplierCreditApplication application =
                mock(SupplierCreditApplication.class);

        when(application.getSupplierCredit()).thenReturn(credit);
        when(application.getAmount()).thenReturn(new BigDecimal(amount));
        when(application.getAppliedAt()).thenReturn(Instant.parse(appliedAt));

        return application;
    }

    private static SupplierBill bill(
            String total,
            String invoiceNumber,
            LocalDate billDate) {
        SupplierBill bill = mock(SupplierBill.class);
        when(bill.getGrandTotal()).thenReturn(new BigDecimal(total));
        when(bill.getSupplierInvoiceNumber()).thenReturn(invoiceNumber);
        when(bill.getBillDate()).thenReturn(billDate);
        return bill;
    }

    private static SupplierBillPayment payment(
            SupplierBill bill,
            String amount,
            String reference,
            String paidAt) {
        SupplierBillPayment payment = mock(SupplierBillPayment.class);
        when(payment.getSupplierBill()).thenReturn(bill);
        when(payment.getAmount()).thenReturn(new BigDecimal(amount));
        when(payment.getPaymentReference()).thenReturn(reference);
        when(payment.getPaidAt()).thenReturn(Instant.parse(paidAt));
        return payment;
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
