
package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.TrialBalanceResponse;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry.JournalStatus;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalLineRepository;
import com.hardwarestore.erp.accounting.repository.JournalLineRepository.AccountTotals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrialBalanceServiceTest {

    @Mock
    private ChartOfAccountRepository accountRepository;

    @Mock
    private JournalLineRepository journalLineRepository;

    private TrialBalanceService service;

    @BeforeEach
    void setUp() {
        service = new TrialBalanceService(
                accountRepository,
                journalLineRepository
        );
    }

    private ChartOfAccount account(
            String code,
            String name,
            ChartOfAccount.AccountType type
    ) {
        ChartOfAccount account = mock(ChartOfAccount.class);

        UUID id = UUID.randomUUID();

        when(account.getId()).thenReturn(id);
        when(account.getAccountCode()).thenReturn(code);
        when(account.getAccountName()).thenReturn(name);
        when(account.getAccountType()).thenReturn(type);

        return account;
    }

    private AccountTotals totals(
            UUID accountId,
            String debits,
            String credits
    ) {
        BigDecimal debitAmount = new BigDecimal(debits);
        BigDecimal creditAmount = new BigDecimal(credits);

        return new AccountTotals() {
            @Override
            public UUID getAccountId() {
                return accountId;
            }

            @Override
            public BigDecimal getTotalDebits() {
                return debitAmount;
            }

            @Override
            public BigDecimal getTotalCredits() {
                return creditAmount;
            }
        };
    }

    @Test
    void calculatesBalancedTrialBalance() {
        LocalDate asOfDate = LocalDate.of(2027, 3, 31);

        ChartOfAccount cash = account(
                "1000",
                "Cash on Hand",
                ChartOfAccount.AccountType.ASSET
        );

        ChartOfAccount capital = account(
                "3000",
                "Owner Capital",
                ChartOfAccount.AccountType.EQUITY
        );

        UUID cashId = cash.getId();
        UUID capitalId = capital.getId();

        List<AccountTotals> accountTotals = List.of(
                totals(cashId, "100.00", "0.00"),
                totals(capitalId, "0.00", "100.00")
        );

        when(accountRepository.findAllByOrderByAccountCodeAsc())
                .thenReturn(List.of(cash, capital));

        when(journalLineRepository.findAccountTotalsAsOf(
                JournalStatus.POSTED,
                asOfDate
        )).thenReturn(accountTotals);

        TrialBalanceResponse response =
                service.getTrialBalance(asOfDate);

        assertEquals(asOfDate, response.asOfDate());
        assertEquals(2, response.accounts().size());

        assertEquals(
                new BigDecimal("100.00"),
                response.accounts().get(0).debitBalance()
        );

        assertEquals(
                new BigDecimal("0.00"),
                response.accounts().get(0).creditBalance()
        );

        assertEquals(
                new BigDecimal("0.00"),
                response.accounts().get(1).debitBalance()
        );

        assertEquals(
                new BigDecimal("100.00"),
                response.accounts().get(1).creditBalance()
        );

        assertEquals(
                new BigDecimal("100.00"),
                response.totalDebit()
        );

        assertEquals(
                new BigDecimal("100.00"),
                response.totalCredit()
        );

        assertTrue(response.balanced());

        verify(journalLineRepository).findAccountTotalsAsOf(
                JournalStatus.POSTED,
                asOfDate
        );
    }

    @Test
    void calculatesNetDebitBalanceWhenAccountHasBothDebitsAndCredits() {
        LocalDate asOfDate = LocalDate.of(2027, 3, 31);

        ChartOfAccount cash = account(
                "1000",
                "Cash on Hand",
                ChartOfAccount.AccountType.ASSET
        );

        UUID cashId = cash.getId();

        List<AccountTotals> accountTotals = List.of(
                totals(cashId, "500.00", "125.00")
        );

        when(accountRepository.findAllByOrderByAccountCodeAsc())
                .thenReturn(List.of(cash));

        when(journalLineRepository.findAccountTotalsAsOf(
                JournalStatus.POSTED,
                asOfDate
        )).thenReturn(accountTotals);

        TrialBalanceResponse response =
                service.getTrialBalance(asOfDate);

        assertEquals(
                new BigDecimal("375.00"),
                response.accounts().get(0).debitBalance()
        );

        assertEquals(
                new BigDecimal("0.00"),
                response.accounts().get(0).creditBalance()
        );

        assertEquals(
                new BigDecimal("375.00"),
                response.totalDebit()
        );

        assertEquals(
                new BigDecimal("0.00"),
                response.totalCredit()
        );

        assertFalse(response.balanced());
    }

    @Test
    void calculatesNetCreditBalanceWhenAccountHasBothDebitsAndCredits() {
        LocalDate asOfDate = LocalDate.of(2027, 3, 31);

        ChartOfAccount capital = account(
                "3000",
                "Owner Capital",
                ChartOfAccount.AccountType.EQUITY
        );

        UUID capitalId = capital.getId();

        List<AccountTotals> accountTotals = List.of(
                totals(capitalId, "50.00", "250.00")
        );

        when(accountRepository.findAllByOrderByAccountCodeAsc())
                .thenReturn(List.of(capital));

        when(journalLineRepository.findAccountTotalsAsOf(
                JournalStatus.POSTED,
                asOfDate
        )).thenReturn(accountTotals);

        TrialBalanceResponse response =
                service.getTrialBalance(asOfDate);

        assertEquals(
                new BigDecimal("0.00"),
                response.accounts().get(0).debitBalance()
        );

        assertEquals(
                new BigDecimal("200.00"),
                response.accounts().get(0).creditBalance()
        );

        assertEquals(
                new BigDecimal("0.00"),
                response.totalDebit()
        );

        assertEquals(
                new BigDecimal("200.00"),
                response.totalCredit()
        );

        assertFalse(response.balanced());
    }

    @Test
    void includesAccountsWithZeroBalances() {
        LocalDate asOfDate = LocalDate.of(2027, 3, 31);

        ChartOfAccount cash = account(
                "1000",
                "Cash on Hand",
                ChartOfAccount.AccountType.ASSET
        );

        ChartOfAccount bank = account(
                "1010",
                "Bank Current Account",
                ChartOfAccount.AccountType.ASSET
        );

        UUID cashId = cash.getId();

        List<AccountTotals> accountTotals = List.of(
                totals(cashId, "100.00", "0.00")
        );

        when(accountRepository.findAllByOrderByAccountCodeAsc())
                .thenReturn(List.of(cash, bank));

        when(journalLineRepository.findAccountTotalsAsOf(
                JournalStatus.POSTED,
                asOfDate
        )).thenReturn(accountTotals);

        TrialBalanceResponse response =
                service.getTrialBalance(asOfDate);

        assertEquals(2, response.accounts().size());

        assertEquals(
                new BigDecimal("0.00"),
                response.accounts().get(1).debitBalance()
        );

        assertEquals(
                new BigDecimal("0.00"),
                response.accounts().get(1).creditBalance()
        );
    }

    @Test
    void requestsOnlyPostedJournalTotalsUpToRequestedDate() {
        LocalDate asOfDate = LocalDate.of(2027, 3, 31);

        when(accountRepository.findAllByOrderByAccountCodeAsc())
                .thenReturn(List.of());

        when(journalLineRepository.findAccountTotalsAsOf(
                JournalStatus.POSTED,
                asOfDate
        )).thenReturn(List.of());

        service.getTrialBalance(asOfDate);

        verify(journalLineRepository).findAccountTotalsAsOf(
                JournalStatus.POSTED,
                asOfDate
        );
    }

    @Test
    void rejectsNullReportingDate() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.getTrialBalance(null)
        );

        verifyNoInteractions(
                accountRepository,
                journalLineRepository
        );
    }
}
