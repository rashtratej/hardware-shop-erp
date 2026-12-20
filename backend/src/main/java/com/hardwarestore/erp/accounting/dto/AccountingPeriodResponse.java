
package com.hardwarestore.erp.accounting.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record AccountingPeriodResponse(
        UUID id,
        String periodName,
        LocalDate startDate,
        LocalDate endDate,
        String status,
        Instant closedAt,
        UUID closedBy,
        String closedByName,
        Instant createdAt
) {
}
