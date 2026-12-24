package com.hardwarestore.erp.inventory.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SupplierReturnAllocation(
        UUID productId,
        UUID warehouseId,
        BigDecimal quantity
) {}