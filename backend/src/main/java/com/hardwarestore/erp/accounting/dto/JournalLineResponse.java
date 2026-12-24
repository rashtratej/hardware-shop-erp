package com.hardwarestore.erp.accounting.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record JournalLineResponse(
        UUID id,
        Integer lineNumber,
        UUID accountId,
        String accountCode,
        String accountName,
        String description,
        BigDecimal debitAmount,
        BigDecimal creditAmount
) {
}
