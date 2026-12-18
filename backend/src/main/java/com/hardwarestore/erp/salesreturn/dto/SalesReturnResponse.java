package com.hardwarestore.erp.salesreturn.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SalesReturnResponse(
        UUID id,
        String returnNumber,
        UUID invoiceId,
        String invoiceNumber,
        UUID customerId,
        String customerName,
        String status,
        String reason,
        LocalDate returnDate,
        BigDecimal subtotal,
        BigDecimal discountTotal,
        BigDecimal taxableTotal,
        BigDecimal cgstTotal,
        BigDecimal sgstTotal,
        BigDecimal igstTotal,
        BigDecimal grandTotal,
        Instant createdAt,
        List<ReturnLineResponse> lines
) {
    public record ReturnLineResponse(
            UUID id,
            UUID invoiceLineId,
            UUID productId,
            String sku,
            String productName,
            String hsnCode,
            String uomCode,
            BigDecimal originalQuantity,
            BigDecimal previouslyReturnedQuantity,
            BigDecimal quantity,
            String disposition,
            BigDecimal unitSalePrice,
            BigDecimal discountAmount,
            BigDecimal taxableValue,
            BigDecimal gstRate,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal lineTotal,
            BigDecimal unitCostSnapshot
    ) {}
}
