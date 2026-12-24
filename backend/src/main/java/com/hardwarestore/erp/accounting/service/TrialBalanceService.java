
package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.TrialBalanceAccountResponse;
import com.hardwarestore.erp.accounting.dto.TrialBalanceResponse;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry.JournalStatus;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalLineRepository;
import com.hardwarestore.erp.accounting.repository.JournalLineRepository.AccountTotals;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TrialBalanceService {

    private static final BigDecimal ZERO =
            new BigDecimal("0.00");

    private final ChartOfAccountRepository accountRepository;
    private final JournalLineRepository journalLineRepository;

    public TrialBalanceService(
            ChartOfAccountRepository accountRepository,
            JournalLineRepository journalLineRepository
    ) {
        this.accountRepository = accountRepository;
        this.journalLineRepository = journalLineRepository;
    }

    @Transactional(readOnly = true)
    public TrialBalanceResponse getTrialBalance(LocalDate asOfDate) {

        if (asOfDate == null) {
            throw new IllegalArgumentException(
                    "Trial balance date is required."
            );
        }

        List<ChartOfAccount> accounts =
                accountRepository.findAllByOrderByAccountCodeAsc();

        List<AccountTotals> totals =
                journalLineRepository.findAccountTotalsAsOf(
                        JournalStatus.POSTED,
                        asOfDate
                );

        Map<UUID, AccountTotals> totalsByAccount =
                new HashMap<>();

        for (AccountTotals total : totals) {
            totalsByAccount.put(
                    total.getAccountId(),
                    total
            );
        }

        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;

        List<TrialBalanceAccountResponse> accountResponses =
                new java.util.ArrayList<>();

        for (ChartOfAccount account : accounts) {

            AccountTotals accountTotals =
                    totalsByAccount.get(account.getId());

            BigDecimal debits = accountTotals == null
                    ? ZERO
                    : normalize(accountTotals.getTotalDebits());

            BigDecimal credits = accountTotals == null
                    ? ZERO
                    : normalize(accountTotals.getTotalCredits());

            BigDecimal netBalance = debits.subtract(credits);

            BigDecimal debitBalance = netBalance.signum() > 0
                    ? netBalance
                    : ZERO;

            BigDecimal creditBalance = netBalance.signum() < 0
                    ? netBalance.abs()
                    : ZERO;

            debitBalance = normalize(debitBalance);
            creditBalance = normalize(creditBalance);

            totalDebit = totalDebit.add(debitBalance);
            totalCredit = totalCredit.add(creditBalance);

            accountResponses.add(
                    new TrialBalanceAccountResponse(
                            account.getId(),
                            account.getAccountCode(),
                            account.getAccountName(),
                            account.getAccountType().name(),
                            debitBalance,
                            creditBalance
                    )
            );
        }

        totalDebit = normalize(totalDebit);
        totalCredit = normalize(totalCredit);

        return new TrialBalanceResponse(
                asOfDate,
                accountResponses,
                totalDebit,
                totalCredit,
                totalDebit.compareTo(totalCredit) == 0
        );
    }

    private BigDecimal normalize(BigDecimal amount) {
        if (amount == null) {
            return ZERO;
        }

        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
