package com.hardwarestore.erp.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SalesOrderRequest(
        @NotNull UUID customerId,

        @NotNull LocalDate orderDate,

        @Size(max = 1000)
        String notes,

        @NotEmpty
        List<@Valid SalesOrderItemRequest> items
) {
}
