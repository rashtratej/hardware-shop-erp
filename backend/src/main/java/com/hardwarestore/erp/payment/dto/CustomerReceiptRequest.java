package com.hardwarestore.erp.payment.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CustomerReceiptRequest(
        @NotNull
        @DecimalMin(value = "0.01")
        @Digits(integer = 12, fraction = 2)
        BigDecimal amount,

        @NotBlank
        @Pattern(regexp = "CASH|UPI|BANK_TRANSFER|CARD|CHEQUE|OTHER")
        String paymentMethod,

        @Size(max = 100)
        String transactionReference,

        Instant receivedAt,

        @Size(max = 2000)
        String note,

        @NotNull
        UUID idempotencyKey
) {}
