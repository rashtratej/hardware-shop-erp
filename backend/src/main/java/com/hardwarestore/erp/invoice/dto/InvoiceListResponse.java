package com.hardwarestore.erp.invoice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record InvoiceListResponse(
        UUID id,
        String invoiceNumber,
        String financialYear,
        String documentStatus,
        Instant invoiceDate,
        LocalDate dueDate,
        UUID salesOrderId,
        UUID customerId,
        String customerName,
        BigDecimal grandTotal
) {}
