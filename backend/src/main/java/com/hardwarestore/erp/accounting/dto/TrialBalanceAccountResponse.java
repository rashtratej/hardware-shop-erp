
package com.hardwarestore.erp.accounting.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record TrialBalanceAccountResponse(
        UUID accountId,
        String accountCode,
        String accountName,
        String accountType,
        BigDecimal debitBalance,
        BigDecimal creditBalance
) {
}
