package com.hardwarestore.erp.warehouse.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.warehouse.dto.WarehouseRequest;
import com.hardwarestore.erp.warehouse.dto.WarehouseResponse;
import com.hardwarestore.erp.warehouse.dto.WarehouseStockResponse;
import com.hardwarestore.erp.warehouse.service.WarehouseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/warehouses")
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<WarehouseResponse>> create(
            @Valid @RequestBody WarehouseRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Warehouse created successfully",
                        warehouseService.create(
                                request,
                                authentication.getName()
                        )
                )
        );
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<List<WarehouseResponse>>> getAll(
            @RequestParam(defaultValue = "false") boolean activeOnly
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Warehouses retrieved successfully",
                        warehouseService.getAll(activeOnly)
                )
        );
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<WarehouseResponse>> getById(
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Warehouse retrieved successfully",
                        warehouseService.getById(id)
                )
        );
    }

    @GetMapping("/{id}/stock")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<List<WarehouseStockResponse>>> getStock(
            @PathVariable UUID id,
            @RequestParam(required = false) String search
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Warehouse stock retrieved successfully",
                        warehouseService.getStock(id, search)
                )
        );
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<WarehouseResponse>> activate(
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Warehouse activated successfully",
                        warehouseService.activate(id)
                )
        );
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<WarehouseResponse>> deactivate(
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Warehouse deactivated successfully",
                        warehouseService.deactivate(id)
                )
        );
    }
}
