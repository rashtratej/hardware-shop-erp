package com.hardwarestore.erp.sales.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SalesOrderWarehouseAllocationResponse(
        UUID id,
        UUID warehouseId,
        String warehouseCode,
        String warehouseName,
        BigDecimal dispatchedQuantity,
        BigDecimal unitCostSnapshot,
        BigDecimal lineCostSnapshot
) {}
