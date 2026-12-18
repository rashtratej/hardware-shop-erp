package com.hardwarestore.erp.report.purchase.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.report.purchase.dto.SupplierReceivedValueResponse;
import com.hardwarestore.erp.report.purchase.service.SupplierReceivedValueReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports/purchases")
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
public class SupplierReceivedValueReportController {

    private final SupplierReceivedValueReportService reportService;

    public SupplierReceivedValueReportController(
            SupplierReceivedValueReportService reportService
    ) {
        this.reportService = reportService;
    }

    @GetMapping("/received-value")
    public ApiResponse<List<SupplierReceivedValueResponse>> getReceivedValue(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,

            @RequestParam(required = false)
            UUID supplierId
    ) {
        return ApiResponse.success(
                "Supplier received value report retrieved successfully",
                reportService.getReceivedValue(from, to, supplierId)
        );
    }
}
