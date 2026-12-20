
package com.hardwarestore.erp.accounting.controller;

import com.hardwarestore.erp.accounting.dto.AccountingPeriodRequest;
import com.hardwarestore.erp.accounting.dto.AccountingPeriodResponse;
import com.hardwarestore.erp.accounting.service.AccountingPeriodService;
import com.hardwarestore.erp.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounting/periods")
public class AccountingPeriodController {

    private final AccountingPeriodService periodService;

    public AccountingPeriodController(
            AccountingPeriodService periodService
    ) {
        this.periodService = periodService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<List<AccountingPeriodResponse>>> getAll() {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Accounting periods retrieved successfully",
                        periodService.getAllPeriods()
                )
        );
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AccountingPeriodResponse>> create(
            @Valid @RequestBody AccountingPeriodRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Accounting period created successfully",
                        periodService.createPeriod(request)
                )
        );
    }

    @PostMapping("/{periodId}/close")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AccountingPeriodResponse>> close(
            @PathVariable UUID periodId,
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
                        "Accounting period closed successfully",
                        periodService.closePeriod(periodId, adminId)
                )
        );
    }
}
