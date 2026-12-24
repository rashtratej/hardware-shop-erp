package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SupplierCreditBalanceResponse(
        UUID supplierCreditId,
        String creditNumber,
        UUID supplierId,
        String supplierName,
        BigDecimal grandTotal,
        BigDecimal amountApplied,
        BigDecimal amountRefunded,
        BigDecimal available
) {}
