package com.hardwarestore.erp.accounting.dto;

import com.hardwarestore.erp.accounting.entity.ChartOfAccount;

import java.time.Instant;
import java.util.UUID;

public record ChartOfAccountResponse(
        UUID id,
        String accountCode,
        String accountName,
        ChartOfAccount.AccountType accountType,
        ChartOfAccount.NormalBalance normalBalance,
        UUID parentAccountId,
        String parentAccountCode,
        String parentAccountName,
        boolean systemAccount,
        boolean active,
        String description,
        Instant createdAt,
        Instant updatedAt
) {
}
