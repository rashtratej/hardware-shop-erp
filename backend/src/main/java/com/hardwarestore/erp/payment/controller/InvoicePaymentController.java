package com.hardwarestore.erp.payment.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.payment.dto.*;
import com.hardwarestore.erp.payment.service.InvoicePaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices/{invoiceId}")
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
public class InvoicePaymentController {
    private final InvoicePaymentService service;

    public InvoicePaymentController(InvoicePaymentService service) {
        this.service = service;
    }

    @PostMapping("/payments")
    public ResponseEntity<ApiResponse<PaymentResponse>> recordPayment(
            @PathVariable UUID invoiceId,
            @Valid @RequestBody PaymentRequest request,
            Authentication authentication) {
        PaymentResponse response = service.recordPayment(
                invoiceId, request, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Payment recorded successfully", response));
    }

    @GetMapping("/payments")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> getPayments(
            @PathVariable UUID invoiceId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Invoice payments retrieved", service.getPayments(invoiceId)));
    }

    @GetMapping("/balance")
    public ResponseEntity<ApiResponse<InvoiceBalanceResponse>> getBalance(
            @PathVariable UUID invoiceId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Invoice balance retrieved", service.getBalance(invoiceId)));
    }
}
