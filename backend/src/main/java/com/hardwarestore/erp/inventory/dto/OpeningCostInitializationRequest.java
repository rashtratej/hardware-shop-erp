package com.hardwarestore.erp.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record OpeningCostInitializationRequest(
        @NotNull
        UUID productId,

        @NotNull
        @DecimalMin("0.0000")
        @Digits(integer = 10, fraction = 4)
        BigDecimal unitCost,

        @NotBlank
        @Size(max = 500)
        String notes
) {}