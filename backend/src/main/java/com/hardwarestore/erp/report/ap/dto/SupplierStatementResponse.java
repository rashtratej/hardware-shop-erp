package com.hardwarestore.erp.report.ap.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SupplierStatementResponse(
        UUID supplierId,
        String supplierName,
        LocalDate from,
        LocalDate to,
        BigDecimal openingBalance,
        BigDecimal totalBilled,
        BigDecimal totalPaid,
        BigDecimal totalCredited,
        BigDecimal closingBalance,
        List<StatementLine> transactions
) {
    public record StatementLine(
            LocalDate transactionDate,
            String type,
            String reference,
            BigDecimal debit,
            BigDecimal credit,
            BigDecimal balance
    ) {}
}
