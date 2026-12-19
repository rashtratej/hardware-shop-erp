package com.hardwarestore.erp.warehouse.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.warehouse.dto.StockTransferRequest;
import com.hardwarestore.erp.warehouse.dto.StockTransferResponse;
import com.hardwarestore.erp.warehouse.service.StockTransferService;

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
@RequestMapping("/api/v1/stock-transfers")
public class StockTransferController {

    private final StockTransferService stockTransferService;

    public StockTransferController(
            StockTransferService stockTransferService
    ) {
        this.stockTransferService = stockTransferService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<StockTransferResponse>> create(
            @Valid @RequestBody StockTransferRequest request,
            Authentication authentication
    ) {
        StockTransferResponse response = stockTransferService.getById(
                stockTransferService.createDraft(
                        request,
                        authentication.getName()
                ).getId()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Stock transfer draft created successfully",
                        response
                )
        );
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Page<StockTransferResponse>>> search(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        Page<StockTransferResponse> response = stockTransferService.search(
                status,
                warehouseId,
                PageRequest.of(
                        page,
                        size,
                        Sort.by(Sort.Direction.DESC, "createdAt")
                )
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Stock transfers retrieved successfully",
                        response
                )
        );
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<StockTransferResponse>> getById(
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Stock transfer retrieved successfully",
                        stockTransferService.getById(id)
                )
        );
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<StockTransferResponse>> complete(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        stockTransferService.complete(id, authentication.getName());

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Stock transfer completed successfully",
                        stockTransferService.getById(id)
                )
        );
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<StockTransferResponse>> cancel(
            @PathVariable UUID id
    ) {
        stockTransferService.cancel(id);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Stock transfer cancelled successfully",
                        stockTransferService.getById(id)
                )
        );
    }

    @PostMapping("/{id}/reverse")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<StockTransferResponse>> reverse(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        stockTransferService.reverse(id, authentication.getName());

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Stock transfer reversed successfully",
                        stockTransferService.getById(id)
                )
        );
    }
}
