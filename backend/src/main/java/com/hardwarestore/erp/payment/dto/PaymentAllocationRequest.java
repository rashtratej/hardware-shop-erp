package com.hardwarestore.erp.payment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PaymentAllocationRequest(
        @NotEmpty
        @Size(max = 100)
        List<@NotNull @Valid AllocationLine> allocations
) {
    public record AllocationLine(
            @NotNull UUID invoiceId,

            @NotNull
            @DecimalMin(value = "0.01")
            @Digits(integer = 12, fraction = 2)
            BigDecimal amount
    ) {}
}
