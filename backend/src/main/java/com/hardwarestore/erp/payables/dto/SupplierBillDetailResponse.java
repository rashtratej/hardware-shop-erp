package com.hardwarestore.erp.payables.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SupplierBillDetailResponse(
        UUID id,
        UUID supplierId,
        String supplierName,
        String supplierInvoiceNumber,
        LocalDate billDate,
        LocalDate dueDate,
        String status,
        BigDecimal subtotal,
        BigDecimal taxTotal,
        BigDecimal grandTotal,
        String notes,
        List<SupplierBillItemResponse> items
) {}