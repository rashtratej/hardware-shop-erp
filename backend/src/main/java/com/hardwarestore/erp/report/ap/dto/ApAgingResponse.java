package com.hardwarestore.erp.report.ap.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ApAgingResponse(
        BigDecimal totalOutstanding,
        BigDecimal current,
        BigDecimal days1To30,
        BigDecimal days31To60,
        BigDecimal days61To90,
        BigDecimal over90Days,
        List<SupplierAging> suppliers
) {
    public record SupplierAging(
            UUID supplierId,
            String supplierName,
            BigDecimal outstanding,
            BigDecimal current,
            BigDecimal days1To30,
            BigDecimal days31To60,
            BigDecimal days61To90,
            BigDecimal over90Days
    ) {}
}
