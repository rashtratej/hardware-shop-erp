package com.hardwarestore.erp.sales.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.sales.dto.SalesOrderReasonRequest;
import com.hardwarestore.erp.sales.dto.SalesOrderRequest;
import com.hardwarestore.erp.sales.dto.SalesOrderResponse;
import com.hardwarestore.erp.sales.entity.SalesOrderStatus;
import com.hardwarestore.erp.sales.service.SalesOrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@Validated
@RequestMapping("/api/v1/sales-orders")
public class SalesOrderController {

    private final SalesOrderService salesOrderService;

    public SalesOrderController(SalesOrderService salesOrderService) {
        this.salesOrderService = salesOrderService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> create(
            @Valid @RequestBody SalesOrderRequest request,
            Authentication authentication
    ) {
        SalesOrderResponse response = salesOrderService.create(
                request,
                authentication.getName()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Sales order created successfully",
                        response
                )
        );
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Page<SalesOrderResponse>>> search(
            @RequestParam(required = false) SalesOrderStatus status,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        Page<SalesOrderResponse> response = salesOrderService.search(
                status,
                customerId,
                PageRequest.of(
                        page,
                        size,
                        Sort.by(Sort.Direction.DESC, "createdAt")
                )
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Sales orders retrieved successfully",
                        response
                )
        );
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> getById(
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Sales order retrieved successfully",
                        salesOrderService.getById(id)
                )
        );
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> updateDraft(
            @PathVariable UUID id,
            @Valid @RequestBody SalesOrderRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Draft sales order updated successfully",
                        salesOrderService.updateDraft(id, request)
                )
        );
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> confirm(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Sales order confirmed and stock deducted",
                        salesOrderService.confirm(
                                id,
                                authentication.getName()
                        )
                )
        );
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> cancel(
            @PathVariable UUID id,
            @Valid @RequestBody SalesOrderReasonRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Sales order cancelled successfully",
                        salesOrderService.cancel(id, request.reason())
                )
        );
    }
}
