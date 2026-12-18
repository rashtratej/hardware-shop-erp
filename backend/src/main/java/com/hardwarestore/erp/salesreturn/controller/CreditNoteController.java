package com.hardwarestore.erp.salesreturn.controller;

import com.hardwarestore.erp.common.api.ApiResponse;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteApplicationRequest;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteBalanceResponse;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteRefundRequest;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteResponse;
import com.hardwarestore.erp.salesreturn.service.CreditNoteQueryService;
import com.hardwarestore.erp.salesreturn.service.CreditNoteSettlementService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/credit-notes")
public class CreditNoteController {

    private final CreditNoteSettlementService settlementService;
    private final CreditNoteQueryService queryService;

    public CreditNoteController(
            CreditNoteSettlementService settlementService,
            CreditNoteQueryService queryService
    ) {
        this.settlementService = settlementService;
        this.queryService = queryService;
    }

    @GetMapping("/{creditNoteId}/balance")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<CreditNoteBalanceResponse>> getBalance(
            @PathVariable UUID creditNoteId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Credit note balance retrieved successfully",
                        settlementService.getBalance(creditNoteId)));
    }

    @PostMapping("/{creditNoteId}/applications")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<CreditNoteBalanceResponse>> applyCredit(
            @PathVariable UUID creditNoteId,
            @Valid @RequestBody CreditNoteApplicationRequest request,
            Principal principal
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Credit note applied successfully",
                        settlementService.applyCredit(
                                creditNoteId,
                                request,
                                principal.getName())));
    }

    @PostMapping("/{creditNoteId}/refunds")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<CreditNoteBalanceResponse>> refund(
            @PathVariable UUID creditNoteId,
            @Valid @RequestBody CreditNoteRefundRequest request,
            Principal principal
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Credit note refund recorded successfully",
                        settlementService.refund(
                                creditNoteId,
                                request,
                                principal.getName())));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<List<CreditNoteResponse>>> getCreditNotes() {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Credit notes retrieved successfully",
                        queryService.getCreditNotes()));
    }

    @GetMapping("/{creditNoteId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<CreditNoteResponse>> getCreditNote(
            @PathVariable UUID creditNoteId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Credit note retrieved successfully",
                        queryService.getCreditNote(creditNoteId)));
    }
}
