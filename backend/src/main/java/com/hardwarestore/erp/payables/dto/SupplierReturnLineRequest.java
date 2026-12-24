package com.hardwarestore.erp.payables.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record SupplierReturnLineRequest(
        @NotNull
        UUID goodsReceiptItemId,

        UUID supplierBillItemId,

        @NotNull
        UUID warehouseId,

        @NotNull
        @DecimalMin(value = "0.001")
        @Digits(integer = 11, fraction = 3)
        BigDecimal quantity
) {}
