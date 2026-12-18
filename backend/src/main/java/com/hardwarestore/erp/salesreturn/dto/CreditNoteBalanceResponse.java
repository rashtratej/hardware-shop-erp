package com.hardwarestore.erp.salesreturn.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record CreditNoteBalanceResponse(
        UUID creditNoteId,
        String creditNoteNumber,
        UUID customerId,
        BigDecimal creditNoteTotal,
        BigDecimal amountApplied,
        BigDecimal amountRefunded,
        BigDecimal remainingCredit
) {}