package com.hardwarestore.erp.warehouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record WarehouseRequest(

        @NotBlank(message = "Warehouse code is required")
        @Size(max = 30, message = "Warehouse code cannot exceed 30 characters")
        @Pattern(
                regexp = "^[A-Za-z0-9_-]+$",
                message = "Warehouse code may contain only letters, numbers, underscores and hyphens"
        )
        String code,

        @NotBlank(message = "Warehouse name is required")
        @Size(max = 120, message = "Warehouse name cannot exceed 120 characters")
        String name,

        @Size(max = 1000, message = "Address cannot exceed 1000 characters")
        String address
) {}
