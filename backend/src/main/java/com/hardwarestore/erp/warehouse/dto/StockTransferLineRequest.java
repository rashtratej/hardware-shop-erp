package com.hardwarestore.erp.warehouse.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record StockTransferLineRequest(

        @NotNull(message = "Product is required")
        UUID productId,

        @NotNull(message = "Transfer quantity is required")
        @DecimalMin(value = "0.001", message = "Transfer quantity must be positive")
        @Digits(integer = 11, fraction = 3,
                message = "Transfer quantity supports up to 3 decimal places")
        BigDecimal quantity
) {}
