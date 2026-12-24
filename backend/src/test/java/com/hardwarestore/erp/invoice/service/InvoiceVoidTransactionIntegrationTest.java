package com.hardwarestore.erp.invoice.service;

import com.hardwarestore.erp.accounting.entity.AccountingPeriod;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.entity.JournalLine;
import com.hardwarestore.erp.accounting.entity.JournalEntry.JournalStatus;
import com.hardwarestore.erp.accounting.repository.AccountingPeriodRepository;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.customer.dto.CustomerRequest;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.customer.entity.CustomerType;
import com.hardwarestore.erp.invoice.entity.Invoice;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
class InvoiceVoidTransactionIntegrationTest {

    private static final ZoneId INDIA_ZONE =
            ZoneId.of("Asia/Kolkata");

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private AccountingPeriodRepository accountingPeriodRepository;

    @Test
    void voidInvoice_commitsInvoiceVoidAndPostedReversalTogether() {
        TransactionTemplate tx =
                new TransactionTemplate(transactionManager);

        Fixture fixture = tx.execute(status -> createFixture());
        assertNotNull(fixture);

        when(accountingPeriodRepository.findOpenPeriodForDate(any(LocalDate.class)))
                .thenAnswer(invocation -> Optional.of(
                        entityManager.getReference(
                                AccountingPeriod.class,
                                fixture.periodId()
                        )
                ));

        when(accountingPeriodRepository.findByIdForUpdate(fixture.periodId()))
                .thenAnswer(invocation -> Optional.of(
                        entityManager.getReference(
                                AccountingPeriod.class,
                                fixture.periodId()
                        )
                ));

        invoiceService.voidInvoice(
                fixture.invoiceId(),
                fixture.userId().toString(),
                "Integration test void"
        );

        tx.executeWithoutResult(status -> {
            Invoice invoice = entityManager.find(
                    Invoice.class,
                    fixture.invoiceId()
            );

            assertEquals("VOID", invoice.getDocumentStatus());
            assertNotNull(invoice.getVoidedAt());
            assertEquals(fixture.userId(), invoice.getVoidedBy().getId());
            assertEquals("Integration test void", invoice.getVoidReason());

            JournalEntry original = entityManager.find(
                    JournalEntry.class,
                    fixture.originalJournalId()
            );

            assertEquals(JournalStatus.POSTED, original.getStatus());

            Long reversalCount = entityManager.createQuery(
                    """
                    select count(j)
                    from JournalEntry j
                    where j.reversalOf.id = :originalId
                    """,
                    Long.class
            ).setParameter("originalId", fixture.originalJournalId())
                    .getSingleResult();

            assertEquals(1L, reversalCount);

            JournalEntry reversal = entityManager.createQuery(
                    """
                    select j
                    from JournalEntry j
                    where j.reversalOf.id = :originalId
                    """,
                    JournalEntry.class
            ).setParameter("originalId", fixture.originalJournalId())
                    .getSingleResult();

            assertEquals(JournalStatus.POSTED, reversal.getStatus());
            assertEquals(2, reversal.getLines().size());
        });
    }

    @Test
    void voidInvoice_rollsBackInvoiceAndInsertedReversalWhenPostingFails() {
        TransactionTemplate tx =
                new TransactionTemplate(transactionManager);

        Fixture fixture = tx.execute(status -> createFixture());
        assertNotNull(fixture);

        // Reversal creation succeeds and flushes its INSERT.
        when(accountingPeriodRepository.findOpenPeriodForDate(any(LocalDate.class)))
                .thenAnswer(invocation -> Optional.of(
                        entityManager.getReference(
                                AccountingPeriod.class,
                                fixture.periodId()
                        )
                ));

        // Posting then fails while acquiring the accounting-period lock.
        when(accountingPeriodRepository.findByIdForUpdate(fixture.periodId()))
                .thenReturn(Optional.empty());

        assertThrows(
                RuntimeException.class,
                () -> invoiceService.voidInvoice(
                        fixture.invoiceId(),
                        fixture.userId().toString(),
                        "Integration test rollback"
                )
        );

        // Verify persisted state in a new transaction after rollback.
        tx.executeWithoutResult(status -> {
            Invoice invoice = entityManager.find(
                    Invoice.class,
                    fixture.invoiceId()
            );

            assertEquals("ISSUED", invoice.getDocumentStatus());
            assertNull(invoice.getVoidedAt());
            assertNull(invoice.getVoidedBy());
            assertNull(invoice.getVoidReason());

            JournalEntry original = entityManager.find(
                    JournalEntry.class,
                    fixture.originalJournalId()
            );

            assertEquals(JournalStatus.POSTED, original.getStatus());

            Long reversalCount = entityManager.createQuery(
                    """
                    select count(j)
                    from JournalEntry j
                    where j.reversalOf.id = :originalId
                    """,
                    Long.class
            ).setParameter("originalId", fixture.originalJournalId())
                    .getSingleResult();

            assertEquals(
                    0L,
                    reversalCount,
                    "The inserted reversal must be rolled back."
            );
        });
    }

    private Fixture createFixture() {
        LocalDate today = LocalDate.now(INDIA_ZONE);

        AppUser user = AppUser.createAdmin(
                "invoice-void-it-" + UUID.randomUUID() + "@example.test",
                "Invoice Void Integration Test",
                "test-password-hash"
        );

        entityManager.persist(user);
        entityManager.flush();

        Customer customer = Customer.create(
                new CustomerRequest(
                        "Invoice Void Test Customer",
                        CustomerType.INDIVIDUAL,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                ),
                user.getId()
        );

        entityManager.persist(customer);

        AccountingPeriod period = entityManager.createQuery(
                """
                select p
                from AccountingPeriod p
                where p.startDate <= :today
                  and p.endDate >= :today
                  and p.status = :status
                """,
                AccountingPeriod.class
        )
                .setParameter("today", today)
                .setParameter(
                        "status",
                        AccountingPeriod.PeriodStatus.OPEN
                )
                .getResultStream()
                .findFirst()
                .orElseGet(() -> {
                    AccountingPeriod created = AccountingPeriod.create(
                            "IT" + UUID.randomUUID(),
                            today.minusDays(1),
                            today.plusDays(1)
                    );
                    entityManager.persist(created);
                    entityManager.flush();
                    return created;
                });

        Map<String, ChartOfAccount> accounts =
                entityManager.createQuery(
                        """
                        select a
                        from ChartOfAccount a
                        where a.accountCode in :codes
                        """,
                        ChartOfAccount.class
                )
                .setParameter("codes", java.util.List.of("1100", "4000"))
                .getResultList()
                .stream()
                .collect(Collectors.toMap(
                        ChartOfAccount::getAccountCode,
                        account -> account
                ));

        ChartOfAccount receivables = accounts.get("1100");
        ChartOfAccount revenue = accounts.get("4000");

        assertNotNull(receivables, "Accounts Receivable account 1100 is required.");
        assertNotNull(revenue, "Sales Revenue account 4000 is required.");

        String uniqueSuffix = UUID.randomUUID().toString();
        int financialYearStart = today.getMonthValue() >= 4
                ? today.getYear()
                : today.getYear() - 1;

        Invoice invoice = Invoice.issue(
                "IT" + uniqueSuffix,
                financialYearStart + "-" + (financialYearStart + 1),
                Instant.now(),
                today.plusDays(30),
                customer,
                null,
                null,
                "Integration Test Shop",
                null,
                "Integration Test Address",
                "19",
                customer.getName(),
                null,
                null,
                "19",
                new BigDecimal("100.00"),
                BigDecimal.ZERO.setScale(2),
                new BigDecimal("100.00"),
                BigDecimal.ZERO.setScale(2),
                BigDecimal.ZERO.setScale(2),
                BigDecimal.ZERO.setScale(2),
                new BigDecimal("100.00"),
                user
        );

        entityManager.persist(invoice);
        entityManager.flush();

        JournalEntry original = JournalEntry.create(
                "IT" + UUID.randomUUID(),
                today,
                "Integration test customer invoice",
                period,
                "CUSTOMER_INVOICE",
                invoice.getId(),
                user
        );

        original.addLine(JournalLine.debit(
                1,
                receivables,
                new BigDecimal("100.00"),
                "Accounts receivable"
        ));

        original.addLine(JournalLine.credit(
                2,
                revenue,
                new BigDecimal("100.00"),
                "Sales revenue"
        ));

        entityManager.persist(original);
        entityManager.flush();

        original.markPosted(user);
        entityManager.flush();

        return new Fixture(
                user.getId(),
                invoice.getId(),
                original.getId(),
                period.getId()
        );
    }

    private record Fixture(
            UUID userId,
            UUID invoiceId,
            UUID originalJournalId,
            UUID periodId
    ) {
    }
}
