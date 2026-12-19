package com.hardwarestore.erp.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record GoodsReceiptItemRequest(

        @NotNull
        UUID purchaseOrderItemId,

        @NotNull
        @DecimalMin("0.001")
        @Digits(integer = 11, fraction = 3)
        BigDecimal receivedQuantity,

        @Size(max = 100)
        List<@NotNull @Valid GoodsReceiptWarehouseAllocationRequest> allocations

) {}
