
package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.ChangeAccountStatusRequest;
import com.hardwarestore.erp.accounting.dto.ChartOfAccountResponse;
import com.hardwarestore.erp.accounting.dto.CreateAccountRequest;
import com.hardwarestore.erp.accounting.dto.UpdateAccountRequest;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChartOfAccountServiceTest {

    @Mock
    private ChartOfAccountRepository accountRepository;

    @Mock
    private EntityManager entityManager;

    private ChartOfAccountService service;

    @BeforeEach
    void setUp() {
        service = new ChartOfAccountService(
                accountRepository,
                entityManager
        );
    }

    private CreateAccountRequest createRequest(
            String code,
            UUID parentId
    ) {
        return new CreateAccountRequest(
                code,
                "Test Account",
                ChartOfAccount.AccountType.ASSET,
                ChartOfAccount.NormalBalance.DEBIT,
                parentId,
                "Test description"
        );
    }

    @Test
    void createsAccountSuccessfully() {
        CreateAccountRequest request = createRequest("1500", null);

        when(accountRepository.existsByAccountCode("1500"))
                .thenReturn(false);

        when(accountRepository.saveAndFlush(any(ChartOfAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ChartOfAccountResponse response = service.createAccount(request);

        assertNotNull(response);
        assertEquals("1500", response.accountCode());
        assertEquals("Test Account", response.accountName());
        assertEquals(ChartOfAccount.AccountType.ASSET, response.accountType());
        assertTrue(response.active());
        assertFalse(response.systemAccount());

        verify(accountRepository).saveAndFlush(any(ChartOfAccount.class));
        verify(entityManager).refresh(any(ChartOfAccount.class));
    }

    @Test
    void rejectsDuplicateAccountCode() {
        when(accountRepository.existsByAccountCode("1500"))
                .thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.createAccount(createRequest("1500", null))
        );

        verify(accountRepository, never())
                .saveAndFlush(any(ChartOfAccount.class));
    }

    @Test
    void rejectsInactiveParentAccount() {
        UUID parentId = UUID.randomUUID();

        ChartOfAccount parent = mock(ChartOfAccount.class);
        when(parent.isActive()).thenReturn(false);

        when(accountRepository.existsByAccountCode("1500"))
                .thenReturn(false);

        when(accountRepository.findById(parentId))
                .thenReturn(Optional.of(parent));

        assertThrows(
                ResourceConflictException.class,
                () -> service.createAccount(createRequest("1500", parentId))
        );

        verify(accountRepository, never())
                .saveAndFlush(any(ChartOfAccount.class));
    }

    @Test
    void rejectsNonexistentParentAccount() {
        UUID parentId = UUID.randomUUID();

        when(accountRepository.existsByAccountCode("1500"))
                .thenReturn(false);

        when(accountRepository.findById(parentId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.createAccount(createRequest("1500", parentId))
        );
    }

    @Test
    void rejectsAccountAsItsOwnParent() {
        UUID accountId = UUID.randomUUID();

        ChartOfAccount account = mock(ChartOfAccount.class);

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(
                ResourceConflictException.class,
                () -> service.updateAccount(
                        accountId,
                        new UpdateAccountRequest(
                                "Updated Account",
                                accountId,
                                "Description"
                        )
                )
        );

        verify(account, never()).updateDetails(any(), any(), any());
    }

    @Test
    void rejectsCircularParentAccountRelationship() {
        UUID accountId = UUID.randomUUID();
        UUID descendantId = UUID.randomUUID();

        ChartOfAccount account = mock(ChartOfAccount.class);
        ChartOfAccount descendant = mock(ChartOfAccount.class);

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        when(accountRepository.findById(descendantId))
                .thenReturn(Optional.of(descendant));

        when(descendant.isActive()).thenReturn(true);
        when(descendant.getId()).thenReturn(descendantId);
        when(descendant.getParentAccount()).thenReturn(account);

        when(account.getId()).thenReturn(accountId);

        assertThrows(
                ResourceConflictException.class,
                () -> service.updateAccount(
                        accountId,
                        new UpdateAccountRequest(
                                "Updated Account",
                                descendantId,
                                "Description"
                        )
                )
        );

        verify(account, never()).updateDetails(any(), any(), any());
    }

    @Test
    void rejectsUpdatingSystemAccount() {
        UUID accountId = UUID.randomUUID();

        ChartOfAccount account = mock(ChartOfAccount.class);

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        doThrow(new IllegalStateException(
                "System account details cannot be modified through this operation."
        )).when(account).updateDetails(any(), any(), any());

        assertThrows(
                IllegalStateException.class,
                () -> service.updateAccount(
                        accountId,
                        new UpdateAccountRequest(
                                "Updated Account",
                                null,
                                "Description"
                        )
                )
        );
    }

    @Test
    void rejectsDeactivatingSystemAccount() {
        UUID accountId = UUID.randomUUID();

        ChartOfAccount account = mock(ChartOfAccount.class);

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        when(account.isActive()).thenReturn(true);

        doThrow(new IllegalStateException(
                "System accounts cannot be deactivated."
        )).when(account).changeActiveStatus(false);

        assertThrows(
                IllegalStateException.class,
                () -> service.changeAccountStatus(accountId, false)
        );
    }

    @Test
    void rejectsChangingAccountToExistingStatus() {
        UUID accountId = UUID.randomUUID();

        ChartOfAccount account = mock(ChartOfAccount.class);

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        when(account.isActive()).thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.changeAccountStatus(accountId, true)
        );

        verify(account, never()).changeActiveStatus(anyBoolean());
    }

    @Test
    void rejectsRetrievingNonexistentAccount() {
        UUID accountId = UUID.randomUUID();

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.getAccount(accountId)
        );
    }
}
