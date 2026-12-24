
package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record SupplierBillBalanceResponse(
        UUID supplierBillId,
        UUID supplierId,
        String supplierName,
        String supplierInvoiceNumber,
        LocalDate billDate,
        LocalDate dueDate,
        String billStatus,
        String paymentStatus,
        BigDecimal billTotal,
        BigDecimal amountPaid,
        BigDecimal amountCredited,
        BigDecimal outstanding
) {}
