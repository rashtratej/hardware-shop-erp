package com.hardwarestore.erp.accounting.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record JournalEntryResponse(
        UUID id,
        String journalNumber,
        LocalDate journalDate,
        String description,
        String status,
        UUID accountingPeriodId,
        String accountingPeriodName,
        String sourceType,
        UUID sourceId,
        UUID reversalOfId,
        UUID createdById,
        String createdByName,
        UUID postedById,
        String postedByName,
        Instant createdAt,
        Instant postedAt,
        BigDecimal totalDebits,
        BigDecimal totalCredits,
        List<JournalLineResponse> lines
) {
}
