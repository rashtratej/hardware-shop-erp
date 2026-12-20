
package com.hardwarestore.erp.accounting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record AccountingPeriodRequest(

        @NotBlank(message = "Period name is required")
        @Size(max = 40, message = "Period name cannot exceed 40 characters")
        String periodName,

        @NotNull(message = "Period start date is required")
        LocalDate startDate,

        @NotNull(message = "Period end date is required")
        LocalDate endDate

) {
}
