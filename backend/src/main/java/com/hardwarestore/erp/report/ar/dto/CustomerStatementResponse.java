package com.hardwarestore.erp.report.ar.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CustomerStatementResponse(
        UUID customerId,
        String customerName,
        BigDecimal totalInvoiced,
        BigDecimal totalPaid,
        BigDecimal totalCredited,
        BigDecimal outstanding,
        List<StatementLine> invoices
) {
    public record StatementLine(
            UUID invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            LocalDate dueDate,
            BigDecimal invoiceTotal,
            BigDecimal amountPaid,
            BigDecimal amountCredited,
            BigDecimal outstanding,
            String documentStatus
    ) {}
}