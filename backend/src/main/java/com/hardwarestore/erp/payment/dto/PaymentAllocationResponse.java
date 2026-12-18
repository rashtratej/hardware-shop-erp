package com.hardwarestore.erp.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentAllocationResponse(
        UUID id,
        UUID paymentId,
        UUID invoiceId,
        String invoiceNumber,
        BigDecimal amount,
        Instant createdAt
) {}
