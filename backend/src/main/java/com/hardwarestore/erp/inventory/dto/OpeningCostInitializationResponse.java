package com.hardwarestore.erp.inventory.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record OpeningCostInitializationResponse(
        UUID productId,
        String sku,
        String productName,
        String warehouseCode,
        BigDecimal quantityOnHand,
        BigDecimal unitCost,
        BigDecimal totalValue,
        String notes,
        UUID auditId
) {}