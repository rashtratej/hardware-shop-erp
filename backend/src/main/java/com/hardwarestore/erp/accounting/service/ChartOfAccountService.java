
package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.ChartOfAccountResponse;
import com.hardwarestore.erp.accounting.dto.CreateAccountRequest;
import com.hardwarestore.erp.accounting.dto.UpdateAccountRequest;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ChartOfAccountService {

    private final ChartOfAccountRepository accountRepository;
    private final EntityManager entityManager;

    public ChartOfAccountService(
            ChartOfAccountRepository accountRepository,
            EntityManager entityManager
    ) {
        this.accountRepository = accountRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<ChartOfAccountResponse> getAllAccounts() {
        return accountRepository.findAll(
                        Sort.by(Sort.Direction.ASC, "accountCode")
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ChartOfAccountResponse> getAccountsByType(
            ChartOfAccount.AccountType accountType
    ) {
        return accountRepository
                .findByAccountTypeOrderByAccountCodeAsc(accountType)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ChartOfAccountResponse getAccount(UUID accountId) {
        return toResponse(findAccount(accountId));
    }

    @Transactional
    public ChartOfAccountResponse createAccount(
            CreateAccountRequest request
    ) {
        String accountCode = request.accountCode().trim();

        if (accountRepository.existsByAccountCode(accountCode)) {
            throw new ResourceConflictException(
                    "An account with this account code already exists."
            );
        }

        ChartOfAccount parent = resolveParent(
                request.parentAccountId(),
                null
        );

        ChartOfAccount account = ChartOfAccount.create(
                accountCode,
                request.accountName(),
                request.accountType(),
                request.normalBalance(),
                parent,
                request.description()
        );

        try {
            ChartOfAccount saved = accountRepository.saveAndFlush(account);
            entityManager.refresh(saved);
            return toResponse(saved);

        } catch (DataIntegrityViolationException exception) {
            throw new ResourceConflictException(
                    "An account with this account code already exists."
            );
        }
    }

    @Transactional
    public ChartOfAccountResponse updateAccount(
            UUID accountId,
            UpdateAccountRequest request
    ) {
        ChartOfAccount account = findAccount(accountId);

        ChartOfAccount parent = resolveParent(
                request.parentAccountId(),
                accountId
        );

        account.updateDetails(
                request.accountName(),
                parent,
                request.description()
        );

        entityManager.flush();
        entityManager.refresh(account);

        return toResponse(account);
    }

    @Transactional
    public ChartOfAccountResponse changeAccountStatus(
            UUID accountId,
            boolean active
    ) {
        ChartOfAccount account = findAccount(accountId);

        if (account.isActive() == active) {
            throw new ResourceConflictException(
                    "Account already has the requested status."
            );
        }

        account.changeActiveStatus(active);

        entityManager.flush();
        entityManager.refresh(account);

        return toResponse(account);
    }

    private ChartOfAccount findAccount(UUID accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Chart of account not found."
                ));
    }

    private ChartOfAccount resolveParent(
            UUID parentAccountId,
            UUID accountId
    ) {
        if (parentAccountId == null) {
            return null;
        }

        ChartOfAccount parent = findAccount(parentAccountId);

        if (!parent.isActive()) {
            throw new ResourceConflictException(
                    "Parent account must be active."
            );
        }

        if (parentAccountId.equals(accountId)) {
            throw new ResourceConflictException(
                    "An account cannot be its own parent."
            );
        }

        ChartOfAccount current = parent;

        while (current != null) {
            if (current.getId().equals(accountId)) {
                throw new ResourceConflictException(
                        "Circular parent-account relationships are not allowed."
                );
            }

            current = current.getParentAccount();
        }

        return parent;
    }

    private ChartOfAccountResponse toResponse(
            ChartOfAccount account
    ) {
        ChartOfAccount parent = account.getParentAccount();

        return new ChartOfAccountResponse(
                account.getId(),
                account.getAccountCode(),
                account.getAccountName(),
                account.getAccountType(),
                account.getNormalBalance(),
                parent == null ? null : parent.getId(),
                parent == null ? null : parent.getAccountCode(),
                parent == null ? null : parent.getAccountName(),
                account.isSystemAccount(),
                account.isActive(),
                account.getDescription(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }
}
