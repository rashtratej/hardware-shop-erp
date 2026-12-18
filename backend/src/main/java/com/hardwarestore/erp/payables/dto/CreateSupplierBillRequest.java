package com.hardwarestore.erp.payables.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateSupplierBillRequest(
        @NotNull UUID supplierId,

        @NotBlank
        @Size(max = 100)
        String supplierInvoiceNumber,

        @NotNull LocalDate billDate,
        @NotNull LocalDate dueDate,

        @Size(max = 1000)
        String notes,

        @NotEmpty
        @Size(max = 200)
        List<@Valid SupplierBillLineRequest> items
) {}
