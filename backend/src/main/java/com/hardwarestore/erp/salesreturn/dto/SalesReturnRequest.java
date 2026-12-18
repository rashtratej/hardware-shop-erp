package com.hardwarestore.erp.salesreturn.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SalesReturnRequest(
        @NotNull UUID invoiceId,

        @NotBlank
        @Size(max = 500)
        String reason,

        @NotNull
        LocalDate returnDate,

        @NotEmpty
        @Size(max = 100)
        List<@NotNull @Valid ReturnLineRequest> lines
) {
    public record ReturnLineRequest(
            @NotNull UUID invoiceLineId,

            @NotNull
            @DecimalMin(value = "0.001")
            @Digits(integer = 11, fraction = 3)
            BigDecimal quantity,

            @NotBlank
            @Pattern(regexp = "RESTOCK|DAMAGED")
            String disposition
    ) {}
}
