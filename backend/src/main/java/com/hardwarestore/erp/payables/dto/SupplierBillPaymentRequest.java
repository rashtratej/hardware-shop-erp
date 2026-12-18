package com.hardwarestore.erp.payables.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public record SupplierBillPaymentRequest(
        @NotNull
        @DecimalMin(value = "0.01")
        @Digits(integer = 12, fraction = 2)
        BigDecimal amount,

        @NotBlank
        @Pattern(regexp = "CASH|UPI|BANK_TRANSFER|CARD|CHEQUE|OTHER")
        String paymentMethod,

        @Size(max = 100)
        String paymentReference,

        Instant paidAt
) {}
