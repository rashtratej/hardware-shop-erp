package com.hardwarestore.erp.inventory.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SalesDispatchCost(
        UUID productId,
        UUID warehouseId,
        BigDecimal quantity,
        BigDecimal unitCost,
        BigDecimal lineCost
) {}
