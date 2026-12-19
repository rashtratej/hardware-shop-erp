package com.hardwarestore.erp.warehouse.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record StockTransferLineResponse(
        UUID id,
        UUID productId,
        String sku,
        String productName,
        String uomCode,
        BigDecimal quantity,
        BigDecimal unitCostSnapshot,
        BigDecimal lineValue
) {}
