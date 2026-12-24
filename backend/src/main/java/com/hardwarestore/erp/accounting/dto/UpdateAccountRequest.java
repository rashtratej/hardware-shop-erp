package com.hardwarestore.erp.accounting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record UpdateAccountRequest(

        @NotBlank
        @Size(max = 120)
        String accountName,

        UUID parentAccountId,

        @Size(max = 500)
        String description

) {
}
