package com.hardwarestore.erp.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CustomerReceiptResponse(
        UUID id,
        UUID customerId,
        String customerName,
        String paymentType,
        BigDecimal amount,
        BigDecimal allocatedAmount,
        BigDecimal unallocatedAmount,
        String paymentMethod,
        String transactionReference,
        Instant receivedAt,
        String note,
        UUID recordedBy
) {}
