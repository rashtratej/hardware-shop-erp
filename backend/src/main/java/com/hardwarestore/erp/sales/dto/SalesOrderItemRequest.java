package com.hardwarestore.erp.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SalesOrderItemRequest(
        @NotNull UUID productId,

        @NotNull
        @DecimalMin("0.001")
        @Digits(integer = 11, fraction = 3)
        BigDecimal quantity,

        @DecimalMin("0.00")
        @Digits(integer = 12, fraction = 2)
        BigDecimal unitSalePrice,

        List<@NotNull @Valid SalesOrderWarehouseAllocationRequest> allocations
) {}
