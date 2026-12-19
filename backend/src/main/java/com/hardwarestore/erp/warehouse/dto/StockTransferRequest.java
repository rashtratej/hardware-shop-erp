package com.hardwarestore.erp.warehouse.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record StockTransferRequest(

        @NotNull(message = "Source warehouse is required")
        UUID sourceWarehouseId,

        @NotNull(message = "Destination warehouse is required")
        UUID destinationWarehouseId,

        @Size(max = 2000, message = "Note cannot exceed 2000 characters")
        String note,

        @NotEmpty(message = "At least one transfer line is required")
        @Size(max = 100, message = "A transfer cannot exceed 100 lines")
        List<@NotNull @Valid StockTransferLineRequest> lines
) {}
