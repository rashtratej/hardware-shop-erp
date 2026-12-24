
package com.hardwarestore.erp.accounting.controller;

import com.hardwarestore.erp.accounting.dto.ChangeAccountStatusRequest;
import com.hardwarestore.erp.accounting.dto.ChartOfAccountResponse;
import com.hardwarestore.erp.accounting.dto.CreateAccountRequest;
import com.hardwarestore.erp.accounting.dto.UpdateAccountRequest;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.service.ChartOfAccountService;
import com.hardwarestore.erp.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounting/accounts")
public class ChartOfAccountController {

    private final ChartOfAccountService accountService;

    public ChartOfAccountController(
            ChartOfAccountService accountService
    ) {
        this.accountService = accountService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<List<ChartOfAccountResponse>>> getAll(
            @RequestParam(required = false)
            ChartOfAccount.AccountType accountType
    ) {
        List<ChartOfAccountResponse> accounts =
                accountType == null
                        ? accountService.getAllAccounts()
                        : accountService.getAccountsByType(accountType);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Chart of accounts retrieved successfully",
                        accounts
                )
        );
    }

    @GetMapping("/{accountId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ApiResponse<ChartOfAccountResponse>> getById(
            @PathVariable UUID accountId
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Account retrieved successfully",
                        accountService.getAccount(accountId)
                )
        );
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ChartOfAccountResponse>> create(
            @Valid @RequestBody CreateAccountRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Account created successfully",
                        accountService.createAccount(request)
                )
        );
    }

    @PutMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ChartOfAccountResponse>> update(
            @PathVariable UUID accountId,
            @Valid @RequestBody UpdateAccountRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Account updated successfully",
                        accountService.updateAccount(accountId, request)
                )
        );
    }

    @PatchMapping("/{accountId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ChartOfAccountResponse>> changeStatus(
            @PathVariable UUID accountId,
            @Valid @RequestBody ChangeAccountStatusRequest request
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        "Account status updated successfully",
                        accountService.changeAccountStatus(
                                accountId,
                                request.active()
                        )
                )
        );
    }
}
