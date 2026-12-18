package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SupplierBillItemResponse(
        UUID id,
        UUID goodsReceiptItemId,
        String productName,
        String sku,
        BigDecimal billedQuantity,
        BigDecimal unitCost,
        BigDecimal gstRate,
        BigDecimal taxableAmount,
        BigDecimal taxAmount,
        BigDecimal lineTotal
) {}