package com.hardwarestore.erp.payables.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateSupplierReturnRequest(
        @NotNull
        UUID supplierId,

        @NotNull
        LocalDate returnDate,

        @NotBlank
        @Size(max = 500)
        String reason,

        @Size(max = 1000)
        String notes,

        @NotEmpty
        @Size(max = 200)
        List<@NotNull @Valid SupplierReturnLineRequest> items
) {}
