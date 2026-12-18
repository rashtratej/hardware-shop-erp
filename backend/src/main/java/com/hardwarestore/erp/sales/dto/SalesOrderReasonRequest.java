package com.hardwarestore.erp.sales.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SalesOrderReasonRequest(
        @NotBlank
        @Size(max = 500)
        String reason
) {
}
