package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SupplierReturnResponse(
        UUID id,
        String returnNumber,
        String financialYear,
        UUID supplierId,
        String supplierName,
        String status,
        LocalDate returnDate,
        String reason,
        String notes,
        BigDecimal creditTotal,
        Instant createdAt,
        List<SupplierReturnLineResponse> items
) {}
