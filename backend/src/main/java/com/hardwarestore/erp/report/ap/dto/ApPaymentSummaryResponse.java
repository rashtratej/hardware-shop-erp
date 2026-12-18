package com.hardwarestore.erp.report.ap.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ApPaymentSummaryResponse(
        LocalDate from,
        LocalDate to,
        long paymentCount,
        BigDecimal totalPaid,
        List<PaymentMethodSummary> methods
) {
    public record PaymentMethodSummary(
            String paymentMethod,
            long paymentCount,
            BigDecimal totalAmount
    ) {}
}