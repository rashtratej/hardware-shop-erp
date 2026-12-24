package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SupplierReturnLineResponse(
        UUID id,
        UUID goodsReceiptItemId,
        UUID supplierBillItemId,
        UUID productId,
        String productName,
        String sku,
        UUID warehouseId,
        String warehouseCode,
        BigDecimal quantity,
        BigDecimal baselineUnitCost,
        BigDecimal supplierCreditAmount,
        BigDecimal inventoryValue
) {}
