package com.hardwarestore.erp.payables.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.payables.dto.CreateSupplierBillRequest;
import com.hardwarestore.erp.payables.dto.SupplierBillResponse;
import com.hardwarestore.erp.payables.service.SupplierBillService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.hardwarestore.erp.payables.dto.SupplierBillDetailResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/supplier-bills")
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
public class SupplierBillController {

    private final SupplierBillService service;

    public SupplierBillController(SupplierBillService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SupplierBillResponse>> createDraft(
            @Valid @RequestBody CreateSupplierBillRequest request,
            Authentication authentication) {
        SupplierBillResponse response = service.createDraft(
                request, authentication.getName());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Supplier bill draft created", response));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{billId}/issue")
    public ResponseEntity<ApiResponse<SupplierBillResponse>> issue(
            @PathVariable UUID billId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Supplier bill issued", service.issue(billId)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{billId}/void")
    public ResponseEntity<ApiResponse<SupplierBillResponse>> voidDraft(
            @PathVariable UUID billId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Supplier bill draft voided", service.voidDraft(billId)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<SupplierBillResponse>>> search(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        return ResponseEntity.ok(ApiResponse.success(
                "Supplier bills retrieved successfully",
                service.search(status, supplierId, pageable)
        ));
    }

    @GetMapping("/{billId}")
    public ResponseEntity<ApiResponse<SupplierBillDetailResponse>> getById(
            @PathVariable UUID billId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Supplier bill retrieved successfully",
                service.getDetail(billId)
        ));
    }
}
