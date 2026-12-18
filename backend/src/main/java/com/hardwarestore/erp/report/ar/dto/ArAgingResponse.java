package com.hardwarestore.erp.report.ar.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ArAgingResponse(
        BigDecimal totalOutstanding,
        BigDecimal current,
        BigDecimal days1To30,
        BigDecimal days31To60,
        BigDecimal days61To90,
        BigDecimal days91Plus,
        List<CustomerAging> customers
) {
    public record CustomerAging(
            UUID customerId,
            String customerName,
            BigDecimal outstanding,
            BigDecimal current,
            BigDecimal days1To30,
            BigDecimal days31To60,
            BigDecimal days61To90,
            BigDecimal days91Plus
    ) {}
}
