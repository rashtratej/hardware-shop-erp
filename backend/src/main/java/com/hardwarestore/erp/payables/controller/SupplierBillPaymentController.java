package com.hardwarestore.erp.payables.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.payables.dto.SupplierBillBalanceResponse;
import com.hardwarestore.erp.payables.dto.SupplierBillPaymentRequest;
import com.hardwarestore.erp.payables.dto.SupplierBillPaymentResponse;
import com.hardwarestore.erp.payables.service.SupplierBillPaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/supplier-bills/{billId}")
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
public class SupplierBillPaymentController {

    private final SupplierBillPaymentService service;

    public SupplierBillPaymentController(
            SupplierBillPaymentService service) {
        this.service = service;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/payments")
    public ResponseEntity<ApiResponse<SupplierBillPaymentResponse>> recordPayment(
            @PathVariable UUID billId,
            @Valid @RequestBody SupplierBillPaymentRequest request,
            Authentication authentication) {
        SupplierBillPaymentResponse response = service.recordPayment(
                billId, request, authentication.getName());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Supplier bill payment recorded", response));
    }

    @GetMapping("/payments")
    public ResponseEntity<ApiResponse<List<SupplierBillPaymentResponse>>> getPayments(
            @PathVariable UUID billId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Supplier bill payments retrieved",
                service.getPayments(billId)));
    }

    @GetMapping("/balance")
    public ResponseEntity<ApiResponse<SupplierBillBalanceResponse>> getBalance(
            @PathVariable UUID billId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Supplier bill balance retrieved",
                service.getBalance(billId)));
    }
}
