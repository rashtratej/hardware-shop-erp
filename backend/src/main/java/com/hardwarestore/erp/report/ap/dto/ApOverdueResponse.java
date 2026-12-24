package com.hardwarestore.erp.report.ap.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ApOverdueResponse(
        LocalDate asOf,
        long billCount,
        BigDecimal totalOverdue,
        List<OverdueBill> bills
) {
    public record OverdueBill(
            UUID billId,
            UUID supplierId,
            String supplierName,
            String supplierInvoiceNumber,
            LocalDate billDate,
            LocalDate dueDate,
            long daysOverdue,
            BigDecimal billTotal,
            BigDecimal paidAmount,
            BigDecimal creditedAmount,
            BigDecimal outstanding
    ) {}
}
