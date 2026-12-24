package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SupplierCreditApplicationResponse(
        UUID id,
        UUID supplierCreditId,
        String creditNumber,
        UUID supplierBillId,
        String supplierInvoiceNumber,
        BigDecimal amount,
        UUID idempotencyKey,
        Instant appliedAt,
        UUID appliedBy
) {}
