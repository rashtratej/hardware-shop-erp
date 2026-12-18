package com.hardwarestore.erp.report.ar.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.report.ar.dto.ArAgingResponse;
import com.hardwarestore.erp.report.ar.dto.CustomerStatementResponse;
import com.hardwarestore.erp.report.ar.service.ArReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports/ar")
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
public class ArReportController {

    private final ArReportService arReportService;

    public ArReportController(ArReportService arReportService) {
        this.arReportService = arReportService;
    }

    @GetMapping("/aging")
    public ResponseEntity<ApiResponse<ArAgingResponse>> getAging() {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Accounts receivable aging retrieved",
                        arReportService.getAging()
                )
        );
    }

    @GetMapping("/customers/{customerId}/statement")
    public ResponseEntity<ApiResponse<CustomerStatementResponse>>
    getCustomerStatement(@PathVariable UUID customerId) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Customer statement retrieved",
                        arReportService.getCustomerStatement(customerId)
                )
        );
    }
}
