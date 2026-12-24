package com.hardwarestore.erp.accounting.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ReverseJournalRequest(
        @NotNull LocalDate reversalDate,
        @Size(max = 500) String description
) {
}
