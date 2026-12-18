package com.hardwarestore.erp.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID invoiceId,
        String invoiceNumber,
        BigDecimal amount,
        String paymentMethod,
        String paymentReference,
        Instant receivedAt,
        UUID receivedBy
) {}
