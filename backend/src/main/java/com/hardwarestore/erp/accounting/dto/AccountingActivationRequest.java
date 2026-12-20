
package com.hardwarestore.erp.accounting.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record AccountingActivationRequest(

        @NotNull(message = "Accounting go-live date is required")
        LocalDate goLiveDate

) {
}
