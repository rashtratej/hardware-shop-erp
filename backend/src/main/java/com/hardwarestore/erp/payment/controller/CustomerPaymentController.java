package com.hardwarestore.erp.payment.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.payment.dto.CustomerReceiptRequest;
import com.hardwarestore.erp.payment.dto.CustomerReceiptResponse;
import com.hardwarestore.erp.payment.dto.PaymentAllocationRequest;
import com.hardwarestore.erp.payment.dto.PaymentAllocationResponse;
import com.hardwarestore.erp.payment.service.CustomerPaymentService;
import com.hardwarestore.erp.payment.service.PaymentAllocationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
public class CustomerPaymentController {

    private final CustomerPaymentService customerPaymentService;
    private final PaymentAllocationService allocationService;

    public CustomerPaymentController(
            CustomerPaymentService customerPaymentService,
            PaymentAllocationService allocationService
    ) {
        this.customerPaymentService = customerPaymentService;
        this.allocationService = allocationService;
    }

    @PostMapping("/customers/{customerId}/receipts")
    public ResponseEntity<ApiResponse<CustomerReceiptResponse>> recordReceipt(
            @PathVariable UUID customerId,
            @Valid @RequestBody CustomerReceiptRequest request,
            Authentication authentication
    ) {
        CustomerReceiptResponse response = customerPaymentService.recordReceipt(
                customerId, request, authentication.getName());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Customer receipt recorded successfully", response));
    }

    @GetMapping("/customers/{customerId}/receipts")
    public ResponseEntity<ApiResponse<List<CustomerReceiptResponse>>> getReceipts(
            @PathVariable UUID customerId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Customer receipts retrieved",
                customerPaymentService.getCustomerReceipts(customerId)));
    }

    @GetMapping("/customer-receipts/{paymentId}")
    public ResponseEntity<ApiResponse<CustomerReceiptResponse>> getReceipt(
            @PathVariable UUID paymentId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Customer receipt retrieved",
                customerPaymentService.getReceipt(paymentId)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/customer-receipts/{paymentId}/allocations")
    public ResponseEntity<ApiResponse<List<PaymentAllocationResponse>>> allocate(
            @PathVariable UUID paymentId,
            @Valid @RequestBody PaymentAllocationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Receipt allocations created",
                        allocationService.allocate(paymentId, request)));
    }

    @GetMapping("/customer-receipts/{paymentId}/allocations")
    public ResponseEntity<ApiResponse<List<PaymentAllocationResponse>>> getAllocations(
            @PathVariable UUID paymentId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Receipt allocations retrieved",
                allocationService.getAllocations(paymentId)));
    }
}
