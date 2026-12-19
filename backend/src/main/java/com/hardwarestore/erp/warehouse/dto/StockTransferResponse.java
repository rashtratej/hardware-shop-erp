package com.hardwarestore.erp.warehouse.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record StockTransferResponse(
        UUID id,
        String transferNumber,
        UUID sourceWarehouseId,
        String sourceWarehouseCode,
        String sourceWarehouseName,
        UUID destinationWarehouseId,
        String destinationWarehouseCode,
        String destinationWarehouseName,
        String status,
        String note,
        UUID createdBy,
        UUID completedBy,
        Instant createdAt,
        Instant completedAt,
        List<StockTransferLineResponse> lines,
        BigDecimal totalQuantity,
        BigDecimal totalValue
) {}
