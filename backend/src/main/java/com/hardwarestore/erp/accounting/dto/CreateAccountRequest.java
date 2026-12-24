package com.hardwarestore.erp.accounting.dto;

import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateAccountRequest(

        @NotBlank
        @Size(max = 30)
        String accountCode,

        @NotBlank
        @Size(max = 120)
        String accountName,

        @NotNull
        ChartOfAccount.AccountType accountType,

        @NotNull
        ChartOfAccount.NormalBalance normalBalance,

        UUID parentAccountId,

        @Size(max = 500)
        String description

) {
}
