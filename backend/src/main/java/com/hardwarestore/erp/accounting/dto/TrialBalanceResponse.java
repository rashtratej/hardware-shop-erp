
package com.hardwarestore.erp.accounting.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record TrialBalanceResponse(
        LocalDate asOfDate,
        List<TrialBalanceAccountResponse> accounts,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        boolean balanced
) {
}
