package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SupplierCreditRefundResponse(
        UUID id,
        UUID supplierCreditId,
        String creditNumber,
        BigDecimal amount,
        String paymentMethod,
        String paymentReference,
        Instant refundedAt,
        String note,
        UUID idempotencyKey,
        UUID recordedBy
) {}
