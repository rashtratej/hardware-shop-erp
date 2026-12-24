package com.hardwarestore.erp.accounting.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record AddJournalLineRequest(
        @NotNull UUID accountId,

        @NotNull
        @DecimalMin("0.00")
        @Digits(integer = 16, fraction = 2)
        BigDecimal debitAmount,

        @NotNull
        @DecimalMin("0.00")
        @Digits(integer = 16, fraction = 2)
        BigDecimal creditAmount,

        @Size(max = 300)
        String description
) {
}
