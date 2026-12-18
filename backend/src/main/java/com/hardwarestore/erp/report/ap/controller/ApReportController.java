package com.hardwarestore.erp.report.ap.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.report.ap.dto.ApAgingResponse;
import com.hardwarestore.erp.report.ap.dto.SupplierStatementResponse;
import com.hardwarestore.erp.report.ap.service.ApReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;
import com.hardwarestore.erp.report.ap.dto.ApOverdueResponse;
import com.hardwarestore.erp.report.ap.dto.ApPaymentSummaryResponse;

@RestController
@RequestMapping("/api/v1/reports/ap")
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
public class ApReportController {

    private final ApReportService apReportService;

    public ApReportController(ApReportService apReportService) {
        this.apReportService = apReportService;
    }

    @GetMapping("/aging")
    public ResponseEntity<ApiResponse<ApAgingResponse>> getAging() {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Accounts payable aging retrieved",
                        apReportService.getAging()
                )
        );
    }

    @GetMapping("/suppliers/{supplierId}/statement")
    public ResponseEntity<ApiResponse<SupplierStatementResponse>>
    getSupplierStatement(
            @PathVariable UUID supplierId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Supplier statement retrieved",
                        apReportService.getSupplierStatement(
                                supplierId,
                                from,
                                to
                        )
                )
        );
    }

    @GetMapping("/overdue")
    public ResponseEntity<ApiResponse<ApOverdueResponse>> getOverdueBills() {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Overdue supplier bills retrieved",
                        apReportService.getOverdueBills()
                )
        );
    }

    @GetMapping("/payment-summary")
    public ResponseEntity<ApiResponse<ApPaymentSummaryResponse>>
    getPaymentSummary(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Supplier payment summary retrieved",
                        apReportService.getPaymentSummary(from, to)
                )
        );
    }
}
