package com.hardwarestore.erp.invoice.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.invoice.dto.InvoiceResponse;
import com.hardwarestore.erp.invoice.dto.InvoiceListResponse;
import com.hardwarestore.erp.invoice.service.InvoiceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@RestController
@RequestMapping("/api/v1/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping("/from-sales-order/{salesOrderId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ResponseEntity<ApiResponse<InvoiceResponse>> issueFromSalesOrder(
            @PathVariable UUID salesOrderId,
            Authentication authentication
    ) {
        InvoiceResponse response = invoiceService.issueFromSalesOrder(
                salesOrderId,
                authentication.getName()
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Invoice issued successfully",
                        response
                ));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ResponseEntity<ApiResponse<Page<InvoiceListResponse>>> getInvoices(
            Pageable pageable
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Invoices retrieved successfully",
                        invoiceService.getInvoices(pageable)
                )
        );
    }

    @GetMapping("/{invoiceId}")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getInvoice(
            @PathVariable UUID invoiceId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Invoice retrieved successfully",
                        invoiceService.getInvoice(invoiceId)
                )
        );
    }
}
