package com.hardwarestore.erp.report.purchase.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SupplierReceivedValueResponse(
        UUID supplierId,
        String supplierName,
        String gstin,
        long receiptCount,
        BigDecimal receivedQuantity,
        BigDecimal taxableReceivedValue,
        BigDecimal gstReceivedValue,
        BigDecimal grossReceivedValue
) {
}
