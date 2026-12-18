package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SupplierBillPaymentResponse(
        UUID id,
        UUID supplierBillId,
        String supplierInvoiceNumber,
        BigDecimal amount,
        String paymentMethod,
        String paymentReference,
        Instant paidAt,
        UUID recordedBy
) {}
