package com.hardwarestore.erp.purchase.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record GoodsReceiptWarehouseAllocationResponse(
        UUID id,
        UUID warehouseId,
        String warehouseCode,
        String warehouseName,
        BigDecimal allocatedQuantity,
        BigDecimal unitCostSnapshot
) {}
