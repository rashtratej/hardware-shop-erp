
package com.hardwarestore.erp.accounting.controller;

import com.hardwarestore.erp.accounting.dto.AccountingActivationRequest;
import com.hardwarestore.erp.accounting.dto.AccountingStatusResponse;
import com.hardwarestore.erp.accounting.service.AccountingActivationService;
import com.hardwarestore.erp.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounting")
public class AccountingController {

    private final AccountingActivationService activationService;

    public AccountingController(
            AccountingActivationService activationService
    ) {
        this.activationService = activationService;
    }

    @GetMapping("/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<AccountingStatusResponse>> getStatus() {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Accounting status retrieved successfully",
                        activationService.getStatus()
                )
        );
    }

    @PostMapping("/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AccountingStatusResponse>> activate(
            @Valid @RequestBody AccountingActivationRequest request,
            Authentication authentication
    ) {

        UUID adminId;

        try {
            adminId = UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Authenticated JWT subject is not a valid user ID"
            );
        }

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Accounting activated successfully",
                        activationService.activate(
                                adminId,
                                request.goLiveDate()
                        )
                )
        );
    }
}
