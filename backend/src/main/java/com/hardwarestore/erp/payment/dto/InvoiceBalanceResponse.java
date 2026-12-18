package com.hardwarestore.erp.payment.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record InvoiceBalanceResponse(
        UUID invoiceId,
        String invoiceNumber,
        String paymentStatus,
        BigDecimal invoiceTotal,
        BigDecimal amountPaid,
        BigDecimal amountCredited,
        BigDecimal outstanding
) {}