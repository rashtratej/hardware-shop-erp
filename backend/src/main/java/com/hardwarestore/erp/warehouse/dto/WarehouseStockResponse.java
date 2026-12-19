package com.hardwarestore.erp.warehouse.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WarehouseStockResponse(
        UUID warehouseId,
        String warehouseCode,
        UUID productId,
        String sku,
        String productName,
        String uomCode,
        BigDecimal quantityOnHand,
        BigDecimal quantityReserved,
        BigDecimal availableQuantity,
        BigDecimal weightedAverageCost,
        boolean costInitialized,
        Instant updatedAt
) {}
