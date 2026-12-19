package com.hardwarestore.erp.sales.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SalesOrderItemResponse(
        UUID id,
        UUID productId,
        String sku,
        String productName,
        String hsnCode,
        String uomCode,
        int lineNumber,
        BigDecimal quantity,
        BigDecimal unitSalePrice,
        BigDecimal gstRate,
        BigDecimal taxableValue,
        BigDecimal taxAmount,
        BigDecimal lineTotal,
        List<SalesOrderWarehouseAllocationResponse> allocations
) {}
