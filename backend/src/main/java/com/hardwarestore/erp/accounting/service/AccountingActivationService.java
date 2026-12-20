
package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.AccountingStatusResponse;
import com.hardwarestore.erp.accounting.entity.AccountingPeriod;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.AccountingPeriodRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
public class AccountingActivationService {

    private final ShopSettingsRepository shopSettingsRepository;
    private final AppUserRepository appUserRepository;
    private final AccountingPeriodRepository accountingPeriodRepository;

    public AccountingActivationService(
            ShopSettingsRepository shopSettingsRepository,
            AppUserRepository appUserRepository,
            AccountingPeriodRepository accountingPeriodRepository
    ) {
        this.shopSettingsRepository = shopSettingsRepository;
        this.appUserRepository = appUserRepository;
        this.accountingPeriodRepository = accountingPeriodRepository;
    }

    @Transactional
    public AccountingStatusResponse activate(
            UUID authenticatedUserId,
            LocalDate goLiveDate
    ) {
        if (authenticatedUserId == null) {
            throw new IllegalArgumentException(
                    "Authenticated administrator is required."
            );
        }

        if (goLiveDate == null) {
            throw new IllegalArgumentException(
                    "Accounting go-live date is required."
            );
        }

        AppUser admin = appUserRepository.findById(authenticatedUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found."
                ));

        if (!admin.isActive() || !"ADMIN".equals(admin.getRole())) {
            throw new IllegalStateException(
                    "An active administrator is required."
            );
        }

        ShopSettings settings = shopSettingsRepository
                .findSingletonForUpdate()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Shop settings have not been configured."
                ));

        if (settings.isAccountingEnabled()) {
            throw new ResourceConflictException(
                    "Accounting is already activated."
            );
        }

        AccountingPeriod period = accountingPeriodRepository
                .findOpenPeriodForDate(goLiveDate)
                .orElseThrow(() -> new ResourceConflictException(
                        "Accounting cannot be activated because no OPEN "
                                + "accounting period covers the selected go-live date."
                ));

        if (period.getStatus() != AccountingPeriod.PeriodStatus.OPEN) {
            throw new ResourceConflictException(
                    "The accounting period covering the go-live date is not open."
            );
        }

        settings.activateAccounting(admin, goLiveDate);

        return new AccountingStatusResponse(
                settings.isAccountingEnabled(),
                settings.getAccountingActivatedAt(),
                admin.getId(),
                admin.getDisplayName(),
                settings.getAccountingGoLiveDate()
        );
    }

    @Transactional(readOnly = true)
    public AccountingStatusResponse getStatus() {

        ShopSettings settings = shopSettingsRepository.findById((short) 1)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Shop settings have not been configured."
                ));

        AppUser activatedBy = settings.getAccountingActivatedBy();

        return new AccountingStatusResponse(
                settings.isAccountingEnabled(),
                settings.getAccountingActivatedAt(),
                activatedBy == null ? null : activatedBy.getId(),
                activatedBy == null ? null : activatedBy.getDisplayName(),
                settings.getAccountingGoLiveDate()
        );
    }
}
