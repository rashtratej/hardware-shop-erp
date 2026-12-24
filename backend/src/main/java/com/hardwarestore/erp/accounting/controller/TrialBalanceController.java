
package com.hardwarestore.erp.accounting.controller;

import com.hardwarestore.erp.accounting.dto.TrialBalanceResponse;
import com.hardwarestore.erp.accounting.service.TrialBalanceService;
import com.hardwarestore.erp.common.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/accounting")
public class TrialBalanceController {

    private final TrialBalanceService trialBalanceService;

    public TrialBalanceController(
            TrialBalanceService trialBalanceService
    ) {
        this.trialBalanceService = trialBalanceService;
    }

    @GetMapping("/trial-balance")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<TrialBalanceResponse>> getTrialBalance(
            @RequestParam LocalDate asOfDate
    ) {

        TrialBalanceResponse response =
                trialBalanceService.getTrialBalance(asOfDate);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Trial balance retrieved successfully",
                        response
                )
        );
    }
}
