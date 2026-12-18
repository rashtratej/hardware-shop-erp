package com.hardwarestore.erp.salesreturn.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.salesreturn.dto.SalesReturnRequest;
import com.hardwarestore.erp.salesreturn.dto.SalesReturnResponse;
import com.hardwarestore.erp.salesreturn.service.SalesReturnService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sales-returns")
public class SalesReturnController {

    private final SalesReturnService salesReturnService;

    public SalesReturnController(SalesReturnService salesReturnService) {
        this.salesReturnService = salesReturnService;
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<SalesReturnResponse>> approve(
            @PathVariable java.util.UUID id,
            Authentication authentication
    ) {
        SalesReturnResponse response = salesReturnService.approve(
                id,
                authentication.getName()
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Sales return approved and credit note issued successfully",
                        response
                )
        );
    }



    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<java.util.List<SalesReturnResponse>>> getSalesReturns() {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales returns retrieved successfully",
                salesReturnService.getSalesReturns()
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<SalesReturnResponse>> getSalesReturn(
            @PathVariable java.util.UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales return retrieved successfully",
                salesReturnService.getSalesReturn(id)
        ));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<SalesReturnResponse>> createDraft(
            @Valid @RequestBody SalesReturnRequest request,
            Authentication authentication
    ) {
        SalesReturnResponse response = salesReturnService.createDraft(
                request,
                authentication.getName()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Draft sales return created successfully",
                        response
                )
        );
    }
}
