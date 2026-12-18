package com.hardwarestore.erp.invoice.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record InvoiceLineResponse(
        UUID id,
        int lineNumber,
        String sku,
        String productName,
        String hsnCode,
        String uomCode,
        BigDecimal quantity,
        BigDecimal unitSalePrice,
        BigDecimal discountAmount,
        BigDecimal taxableValue,
        BigDecimal gstRate,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal lineTotal
) {}
