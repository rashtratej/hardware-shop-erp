package com.hardwarestore.erp.accounting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record CreateJournalRequest(
        @NotNull LocalDate journalDate,

        @NotBlank
        @Size(max = 500)
        String description,

        @Size(max = 60)
        String sourceType,

        UUID sourceId
) {
}
