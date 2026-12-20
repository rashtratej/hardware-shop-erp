package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.AccountingStatusResponse;
import com.hardwarestore.erp.accounting.entity.AccountingPeriod;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.AccountingPeriodRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountingActivationServiceTest {

    @Mock
    private ShopSettingsRepository shopSettingsRepository;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private AccountingPeriodRepository accountingPeriodRepository;

    @Mock
    private AppUser admin;

    @Mock
    private ShopSettings settings;

    @Mock
    private AccountingPeriod period;

    private AccountingActivationService service;
    private UUID adminId;
    private LocalDate goLiveDate;

    @BeforeEach
    void setUp() {
        service = new AccountingActivationService(
                shopSettingsRepository,
                appUserRepository,
                accountingPeriodRepository
        );

        adminId = UUID.randomUUID();
        goLiveDate = LocalDate.of(2027, 4, 1);

        lenient().when(appUserRepository.findById(adminId))
                .thenReturn(Optional.of(admin));
        lenient().when(admin.getId()).thenReturn(adminId);
        lenient().when(admin.getDisplayName()).thenReturn("Test Admin");
        lenient().when(admin.getRole()).thenReturn("ADMIN");
        lenient().when(admin.isActive()).thenReturn(true);

        lenient().when(shopSettingsRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(settings));
        lenient().when(settings.isAccountingEnabled()).thenReturn(false);

        lenient().when(accountingPeriodRepository.findOpenPeriodForDate(goLiveDate))
                .thenReturn(Optional.of(period));
        lenient().when(period.getStatus())
                .thenReturn(AccountingPeriod.PeriodStatus.OPEN);
    }

    @Test
    void rejectsGoLiveDateOutsideEveryAccountingPeriod() {
        when(accountingPeriodRepository.findOpenPeriodForDate(goLiveDate))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceConflictException.class,
                () -> service.activate(adminId, goLiveDate)
        );

        verify(settings, never()).activateAccounting(any(), any());
    }

    @Test
    void rejectsGoLiveDateInsideClosedPeriod() {
        // The repository query deliberately returns only OPEN periods.
        when(accountingPeriodRepository.findOpenPeriodForDate(goLiveDate))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceConflictException.class,
                () -> service.activate(adminId, goLiveDate)
        );

        verify(settings, never()).activateAccounting(any(), any());
    }

    @Test
    void activatesAccountingWhenGoLiveDateIsInsideOpenPeriod() {
        AccountingStatusResponse response = service.activate(adminId, goLiveDate);

        verify(settings).activateAccounting(admin, goLiveDate);
        assertNotNull(response);
        assertEquals(adminId, response.activatedBy());
        assertEquals("Test Admin", response.activatedByName());
    }

    @Test
    void rejectsActivationWhenAccountingIsAlreadyEnabled() {
        when(settings.isAccountingEnabled()).thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.activate(adminId, goLiveDate)
        );

        verifyNoInteractions(accountingPeriodRepository);
        verify(settings, never()).activateAccounting(any(), any());
    }

    @Test
    void rejectsInactiveAdministrator() {
        when(admin.isActive()).thenReturn(false);

        assertThrows(
                IllegalStateException.class,
                () -> service.activate(adminId, goLiveDate)
        );

        verifyNoInteractions(shopSettingsRepository);
        verifyNoInteractions(accountingPeriodRepository);
    }

    @Test
    void rejectsUserWhoIsNotAnAdministrator() {
        when(admin.getRole()).thenReturn("STAFF");

        assertThrows(
                IllegalStateException.class,
                () -> service.activate(adminId, goLiveDate)
        );

        verifyNoInteractions(shopSettingsRepository);
        verifyNoInteractions(accountingPeriodRepository);
    }
}
