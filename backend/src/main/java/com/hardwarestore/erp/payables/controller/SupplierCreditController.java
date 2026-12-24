package com.hardwarestore.erp.payables.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.payables.dto.SupplierCreditApplicationRequest;
import com.hardwarestore.erp.payables.dto.SupplierCreditApplicationResponse;
import com.hardwarestore.erp.payables.dto.SupplierCreditBalanceResponse;
import com.hardwarestore.erp.payables.dto.SupplierCreditRefundRequest;
import com.hardwarestore.erp.payables.dto.SupplierCreditRefundResponse;
import com.hardwarestore.erp.payables.service.SupplierCreditSettlementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/supplier-credits/{creditId}")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class SupplierCreditController {

    private final SupplierCreditSettlementService service;

    public SupplierCreditController(
            SupplierCreditSettlementService service
    ) {
        this.service = service;
    }

    @GetMapping("/balance")
    public ResponseEntity<ApiResponse<SupplierCreditBalanceResponse>> getBalance(
            @PathVariable UUID creditId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Supplier credit balance retrieved",
                service.getBalance(creditId)
        ));
    }

    @GetMapping("/applications")
    public ResponseEntity<ApiResponse<List<SupplierCreditApplicationResponse>>> getApplications(
            @PathVariable UUID creditId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Supplier credit applications retrieved",
                service.getApplications(creditId)
        ));
    }

    @GetMapping("/refunds")
    public ResponseEntity<ApiResponse<List<SupplierCreditRefundResponse>>> getRefunds(
            @PathVariable UUID creditId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Supplier credit refunds retrieved",
                service.getRefunds(creditId)
        ));
    }

    @PostMapping("/applications")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SupplierCreditApplicationResponse>> applyCredit(
            @PathVariable UUID creditId,
            @Valid @RequestBody SupplierCreditApplicationRequest request,
            Authentication authentication
    ) {
        SupplierCreditApplicationResponse response =
                service.applyCredit(
                        creditId,
                        request,
                        authentication.getName()
                );

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Supplier credit applied successfully",
                        response
                )
        );
    }

    @PostMapping("/refunds")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SupplierCreditRefundResponse>> refundCredit(
            @PathVariable UUID creditId,
            @Valid @RequestBody SupplierCreditRefundRequest request,
            Authentication authentication
    ) {
        SupplierCreditRefundResponse response =
                service.refundCredit(
                        creditId,
                        request,
                        authentication.getName()
                );

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Supplier credit refund recorded successfully",
                        response
                )
        );
    }
}
