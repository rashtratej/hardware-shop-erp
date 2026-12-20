
package com.hardwarestore.erp.accounting.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record AccountingStatusResponse(
        boolean enabled,
        Instant activatedAt,
        UUID activatedBy,
        String activatedByName,
        LocalDate goLiveDate
) {
}
