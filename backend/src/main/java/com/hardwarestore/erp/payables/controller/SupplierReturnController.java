package com.hardwarestore.erp.payables.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.payables.dto.CreateSupplierReturnRequest;
import com.hardwarestore.erp.payables.dto.SupplierReturnResponse;
import com.hardwarestore.erp.payables.service.SupplierReturnService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/supplier-returns")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class SupplierReturnController {

    private final SupplierReturnService supplierReturnService;

    public SupplierReturnController(
            SupplierReturnService supplierReturnService) {
        this.supplierReturnService = supplierReturnService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SupplierReturnResponse>> createDraft(
            @Valid @RequestBody CreateSupplierReturnRequest request,
            Authentication authentication) {

        SupplierReturnResponse response =
                supplierReturnService.createDraft(
                        request,
                        authentication.getName());

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Supplier return draft created successfully",
                        response));
    }


    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SupplierReturnResponse>> approve(
            @PathVariable UUID id,
            Authentication authentication) {

        SupplierReturnResponse response =
                supplierReturnService.approve(id, authentication.getName());

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Supplier return approved successfully",
                        response));
    }
}
