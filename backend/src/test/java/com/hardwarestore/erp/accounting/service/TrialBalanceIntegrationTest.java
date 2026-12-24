package com.hardwarestore.erp.accounting.service;

import com.hardwarestore.erp.accounting.dto.TrialBalanceAccountResponse;
import com.hardwarestore.erp.accounting.dto.TrialBalanceResponse;
import com.hardwarestore.erp.accounting.entity.AccountingPeriod;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.entity.JournalLine;
import com.hardwarestore.erp.auth.entity.AppUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
class TrialBalanceIntegrationTest {

    @Autowired
    private TrialBalanceService trialBalanceService;

    @Autowired
    private EntityManager entityManager;



    @Transactional
    @Test
    void includesOnlyPostedJournalsOnOrBeforeReportingDate() {

        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        String debitCode = "ITTB-" + suffix + "-D";
        String creditCode = "ITTB-" + suffix + "-C";
        String zeroCode = "ITTB-" + suffix + "-Z";

        int testYear = 2100
                + Integer.parseInt(suffix.substring(0, 4), 16) % 7000;
        LocalDate asOfDate = LocalDate.of(testYear, 12, 24);


            AppUser user = AppUser.createAdmin(
                    "trial-balance-" + suffix + "@example.test",
                    "Trial Balance Integration Test",
                    "test-password-hash"
            );
            entityManager.persist(user);

            ChartOfAccount debitAccount = ChartOfAccount.create(
                    debitCode,
                    "Trial Balance Test Debit",
                    ChartOfAccount.AccountType.ASSET,
                    ChartOfAccount.NormalBalance.DEBIT,
                    null,
                    "Integration test account"
            );

            ChartOfAccount creditAccount = ChartOfAccount.create(
                    creditCode,
                    "Trial Balance Test Credit",
                    ChartOfAccount.AccountType.LIABILITY,
                    ChartOfAccount.NormalBalance.CREDIT,
                    null,
                    "Integration test account"
            );

            ChartOfAccount zeroAccount = ChartOfAccount.create(
                    zeroCode,
                    "Trial Balance Test Zero",
                    ChartOfAccount.AccountType.ASSET,
                    ChartOfAccount.NormalBalance.DEBIT,
                    null,
                    "Integration test account"
            );

            entityManager.persist(debitAccount);
            entityManager.persist(creditAccount);
            entityManager.persist(zeroAccount);

            AccountingPeriod period = AccountingPeriod.create(
                    "ITTB-PERIOD-" + suffix,
                    asOfDate.minusDays(1),
                    asOfDate.plusDays(1)
            );
            entityManager.persist(period);
            entityManager.flush();


            JournalEntry postedBefore = createJournal(
                    "ITTB-" + suffix + "-BEFORE",
                    asOfDate.minusDays(1),
                    period,
                    user,
                    debitAccount,
                    creditAccount,
                    "125.00"
            );
            entityManager.persist(postedBefore);
            entityManager.flush();
            postedBefore.markPosted(user);
            entityManager.flush();

            JournalEntry draftBefore = createJournal(
                    "ITTB-" + suffix + "-DRAFT",
                    asOfDate,
                    period,
                    user,
                    debitAccount,
                    creditAccount,
                    "700.00"
            );
            entityManager.persist(draftBefore);

            JournalEntry postedAfter = createJournal(
                    "ITTB-" + suffix + "-AFTER",
                    asOfDate.plusDays(1),
                    period,
                    user,
                    debitAccount,
                    creditAccount,
                    "900.00"
            );
            entityManager.persist(postedAfter);
            entityManager.flush();
            postedAfter.markPosted(user);
            entityManager.flush();

            entityManager.flush();

        TrialBalanceResponse response =
                trialBalanceService.getTrialBalance(asOfDate);

        TrialBalanceAccountResponse debit = findAccount(response, debitCode);
        TrialBalanceAccountResponse credit = findAccount(response, creditCode);
        TrialBalanceAccountResponse zero = findAccount(response, zeroCode);

        assertEquals(new BigDecimal("125.00"), debit.debitBalance());
        assertEquals(new BigDecimal("0.00"), debit.creditBalance());

        assertEquals(new BigDecimal("0.00"), credit.debitBalance());
        assertEquals(new BigDecimal("125.00"), credit.creditBalance());

        assertEquals(new BigDecimal("0.00"), zero.debitBalance());
        assertEquals(new BigDecimal("0.00"), zero.creditBalance());
    }

    private JournalEntry createJournal(
            String number,
            LocalDate date,
            AccountingPeriod period,
            AppUser user,
            ChartOfAccount debitAccount,
            ChartOfAccount creditAccount,
            String amount
    ) {
        BigDecimal value = new BigDecimal(amount);

        JournalEntry journal = JournalEntry.create(
                number,
                date,
                "Trial balance integration test",
                period,
                null,
                null,
                user
        );

        journal.addLine(JournalLine.debit(
                1,
                debitAccount,
                value,
                "Test debit"
        ));

        journal.addLine(JournalLine.credit(
                2,
                creditAccount,
                value,
                "Test credit"
        ));

        return journal;
    }

    private TrialBalanceAccountResponse findAccount(
            TrialBalanceResponse response,
            String accountCode
    ) {
        return response.accounts().stream()
                .filter(account -> account.accountCode().equals(accountCode))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "Trial balance account not found: " + accountCode
                ));
    }
}
