package com.hardwarestore.erp.payables.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SupplierCreditRefundRequest(
        @NotNull
        @DecimalMin(value = "0.01")
        @Digits(integer = 12, fraction = 2)
        BigDecimal amount,

        @NotBlank
        @Pattern(regexp = "CASH|UPI|BANK_TRANSFER|CARD|CHEQUE|OTHER")
        String paymentMethod,

        @Size(max = 100)
        String paymentReference,

        @NotNull
        Instant refundedAt,

        @Size(max = 500)
        String note,

        @NotNull
        UUID idempotencyKey
) {}
