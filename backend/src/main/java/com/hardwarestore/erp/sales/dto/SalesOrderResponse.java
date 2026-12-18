package com.hardwarestore.erp.sales.dto;

import com.hardwarestore.erp.sales.entity.SalesOrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SalesOrderResponse(
        UUID id,
        String orderNumber,
        UUID customerId,
        String customerName,
        LocalDate orderDate,
        SalesOrderStatus status,
        BigDecimal subtotal,
        BigDecimal taxTotal,
        BigDecimal grandTotal,
        String notes,
        UUID createdBy,
        Instant createdAt,
        Instant confirmedAt,
        Instant cancelledAt,
        String cancellationReason,
        List<SalesOrderItemResponse> items
) {
}
