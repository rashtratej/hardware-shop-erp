package com.hardwarestore.erp.invoice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record InvoiceResponse(
        UUID id,
        String invoiceNumber,
        String financialYear,
        String documentStatus,
        Instant invoiceDate,
        LocalDate dueDate,
        UUID salesOrderId,
        String sellerName,
        String sellerGstin,
        String sellerAddress,
        String sellerStateCode,
        String customerName,
        String customerGstin,
        String customerAddress,
        String placeOfSupplyStateCode,
        BigDecimal subtotal,
        BigDecimal discountTotal,
        BigDecimal taxableTotal,
        BigDecimal cgstTotal,
        BigDecimal sgstTotal,
        BigDecimal igstTotal,
        BigDecimal grandTotal,
        Instant voidedAt,
        UUID voidedById,
        String voidedByName,
        String voidReason,
        List<InvoiceLineResponse> lines
) {}
