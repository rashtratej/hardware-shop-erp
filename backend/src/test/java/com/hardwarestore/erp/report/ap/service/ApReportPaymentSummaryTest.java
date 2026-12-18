package com.hardwarestore.erp.report.ap.service;

import com.hardwarestore.erp.report.ap.dto.ApPaymentSummaryResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ApReportPaymentSummaryTest {

    @Test
    void aggregatesPaymentMethodsAndIncludesBothDateBoundaries() {
        EntityManager entityManager = mock(EntityManager.class);
        ApReportService service = new ApReportService(entityManager);

        TypedQuery<Object[]> query = mock(TypedQuery.class);

        when(entityManager.createQuery(anyString(), eq(Object[].class)))
                .thenReturn(query);
        when(query.setParameter(anyString(), any()))
                .thenReturn(query);

        when(query.getResultList()).thenReturn(List.of(
                new Object[]{
                        "CASH", 2L, new BigDecimal("300.00")
                },
                new Object[]{
                        "UPI", 1L, new BigDecimal("50.00")
                }
        ));

        LocalDate from = LocalDate.of(2026, 11, 10);
        LocalDate to = LocalDate.of(2026, 11, 20);

        ApPaymentSummaryResponse response =
                service.getPaymentSummary(from, to);

        assertEquals(from, response.from());
        assertEquals(to, response.to());
        assertEquals(3L, response.paymentCount());
        assertMoney("350.00", response.totalPaid());

        assertEquals(2, response.methods().size());

        var cash = response.methods().get(0);
        assertEquals("CASH", cash.paymentMethod());
        assertEquals(2L, cash.paymentCount());
        assertMoney("300.00", cash.totalAmount());

        var upi = response.methods().get(1);
        assertEquals("UPI", upi.paymentMethod());
        assertEquals(1L, upi.paymentCount());
        assertMoney("50.00", upi.totalAmount());

        verify(query).setParameter(
                "startInclusive",
                Instant.parse("2026-11-10T00:00:00Z")
        );

        verify(query).setParameter(
                "endExclusive",
                Instant.parse("2026-11-21T00:00:00Z")
        );

        var queryCaptor = org.mockito.ArgumentCaptor
                .forClass(String.class);

        verify(entityManager).createQuery(
                queryCaptor.capture(),
                eq(Object[].class)
        );

        String jpql = queryCaptor.getValue();

        assertTrue(jpql.contains("join p.supplierBill b"));
        assertTrue(jpql.contains("b.status = 'ISSUED'"));
        assertTrue(jpql.contains("p.paidAt >= :startInclusive"));
        assertTrue(jpql.contains("p.paidAt < :endExclusive"));
        assertTrue(jpql.contains("group by p.paymentMethod"));
    }

    @Test
    void returnsZeroTotalsWhenThereAreNoPayments() {
        EntityManager entityManager = mock(EntityManager.class);
        ApReportService service = new ApReportService(entityManager);

        TypedQuery<Object[]> query = mock(TypedQuery.class);

        when(entityManager.createQuery(anyString(), eq(Object[].class)))
                .thenReturn(query);
        when(query.setParameter(anyString(), any()))
                .thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());

        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);

        ApPaymentSummaryResponse response =
                service.getPaymentSummary(from, to);

        assertEquals(0L, response.paymentCount());
        assertMoney("0.00", response.totalPaid());
        assertTrue(response.methods().isEmpty());
        assertEquals(from, response.from());
        assertEquals(to, response.to());
    }

    @Test
    void rejectsStartDateAfterEndDateBeforeQueryingDatabase() {
        EntityManager entityManager = mock(EntityManager.class);
        ApReportService service = new ApReportService(entityManager);

        LocalDate from = LocalDate.of(2026, 11, 21);
        LocalDate to = LocalDate.of(2026, 11, 20);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.getPaymentSummary(from, to)
        );

        verifyNoInteractions(entityManager);
    }

    private static void assertMoney(
            String expected,
            BigDecimal actual) {
        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual)
        );
    }
}
