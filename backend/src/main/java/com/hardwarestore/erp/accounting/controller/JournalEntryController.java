package com.hardwarestore.erp.accounting.controller;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.dto.ReverseJournalRequest;
import com.hardwarestore.erp.accounting.entity.JournalEntry.JournalStatus;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounting/journals")
public class JournalEntryController {

    private final JournalEntryService journalEntryService;

    public JournalEntryController(
            JournalEntryService journalEntryService
    ) {
        this.journalEntryService = journalEntryService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> createDraft(
            @Valid @RequestBody CreateJournalRequest request,
            Authentication authentication
    ) {
        UUID creatorId = UUID.fromString(authentication.getName());

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Draft journal entry created successfully.",
                        journalEntryService.createDraft(request, creatorId)
                )
        );
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<Page<JournalEntryResponse>>> search(
            @RequestParam(required = false) JournalStatus status,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(required = false) String sourceType,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Journal entries retrieved successfully.",
                        journalEntryService.search(
                                status,
                                fromDate,
                                toDate,
                                sourceType,
                                pageable
                        )
                )
        );
    }

    @GetMapping("/{journalId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> getById(
            @PathVariable UUID journalId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Journal entry retrieved successfully.",
                        journalEntryService.getById(journalId)
                )
        );
    }

    @PostMapping("/{journalId}/lines")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> addLine(
            @PathVariable UUID journalId,
            @Valid @RequestBody AddJournalLineRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Journal line added successfully.",
                        journalEntryService.addLine(journalId, request)
                )
        );
    }

    @DeleteMapping("/{journalId}/lines/{lineId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> removeLine(
            @PathVariable UUID journalId,
            @PathVariable UUID lineId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Journal line removed successfully.",
                        journalEntryService.removeLine(journalId, lineId)
                )
        );
    }

    @PostMapping("/{journalId}/reverse")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> reverse(
            @PathVariable UUID journalId,
            @Valid @RequestBody ReverseJournalRequest request,
            Authentication authentication
    ) {
        UUID creatorId = UUID.fromString(authentication.getName());

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Reversal journal draft created successfully.",
                        journalEntryService.reverse(
                                journalId,
                                request,
                                creatorId
                        )
                )
        );
    }

    @PostMapping("/{journalId}/post")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> post(
            @PathVariable UUID journalId,
            Authentication authentication
    ) {
        UUID posterId = UUID.fromString(authentication.getName());

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Journal entry posted successfully.",
                        journalEntryService.post(journalId, posterId)
                )
        );
    }
}
