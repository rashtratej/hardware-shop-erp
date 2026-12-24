package com.hardwarestore.erp.invoice.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.ReverseJournalRequest;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.invoice.entity.Invoice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class InvoiceAccountingService {

    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private static final String SOURCE_TYPE = "CUSTOMER_INVOICE";

    private final ShopSettingsRepository shopSettingsRepository;
    private final ChartOfAccountRepository chartOfAccountRepository;
    private final JournalEntryService journalEntryService;
    private final JournalEntryRepository journalEntryRepository;

    public InvoiceAccountingService(
            ShopSettingsRepository shopSettingsRepository,
            ChartOfAccountRepository chartOfAccountRepository,
            JournalEntryService journalEntryService,
            JournalEntryRepository journalEntryRepository
    ) {
        this.shopSettingsRepository = shopSettingsRepository;
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.journalEntryService = journalEntryService;
        this.journalEntryRepository = journalEntryRepository;
    }

    @Transactional
    public void postInvoice(Invoice invoice) {

        if (invoice == null || invoice.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted invoice is required for accounting posting."
            );
        }

        ShopSettings settings = shopSettingsRepository
                .findSingletonForUpdate()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Shop settings have not been configured."
                ));

        if (!settings.isAccountingEnabled()) {
            return;
        }

        LocalDate invoiceDate =
                invoice.getInvoiceDate().atZone(INDIA_ZONE).toLocalDate();

        LocalDate goLiveDate = settings.getAccountingGoLiveDate();

        if (goLiveDate == null) {
            throw new ResourceConflictException(
                    "Accounting is enabled but its go-live date is missing."
            );
        }

        if (invoiceDate.isBefore(goLiveDate)) {
            return;
        }

        BigDecimal grandTotal = invoice.getGrandTotal();
        BigDecimal taxableTotal = invoice.getTaxableTotal();

        if (grandTotal == null || grandTotal.signum() <= 0) {
            throw new ResourceConflictException(
                    "Invoice grand total must be positive for accounting posting."
            );
        }

        if (taxableTotal == null || taxableTotal.signum() <= 0) {
            throw new ResourceConflictException(
                    "Invoice taxable total must be positive for accounting posting."
            );
        }

        UUID creatorId = invoice.getCreatedBy().getId();

        ChartOfAccount receivable = requireActiveAccount("1100");
        ChartOfAccount revenue = requireActiveAccount("4000");

        BigDecimal cgst = amountOrZero(invoice.getCgstTotal());
        BigDecimal sgst = amountOrZero(invoice.getSgstTotal());
        BigDecimal igst = amountOrZero(invoice.getIgstTotal());

        ChartOfAccount cgstAccount =
                cgst.signum() > 0 ? requireActiveAccount("2200") : null;

        ChartOfAccount sgstAccount =
                sgst.signum() > 0 ? requireActiveAccount("2210") : null;

        ChartOfAccount igstAccount =
                igst.signum() > 0 ? requireActiveAccount("2220") : null;

        var journal = journalEntryService.createDraft(
                new CreateJournalRequest(
                        invoiceDate,
                        "Customer invoice " + invoice.getInvoiceNumber(),
                        SOURCE_TYPE,
                        invoice.getId()
                ),
                creatorId
        );

        UUID journalId = journal.id();

        addDebit(
                journalId,
                receivable,
                grandTotal,
                "Accounts receivable - " + invoice.getInvoiceNumber()
        );

        addCredit(
                journalId,
                revenue,
                taxableTotal,
                "Sales revenue - " + invoice.getInvoiceNumber()
        );

        if (cgst.signum() > 0) {
            addCredit(
                    journalId,
                    cgstAccount,
                    cgst,
                    "Output CGST - " + invoice.getInvoiceNumber()
            );
        }

        if (sgst.signum() > 0) {
            addCredit(
                    journalId,
                    sgstAccount,
                    sgst,
                    "Output SGST - " + invoice.getInvoiceNumber()
            );
        }

        if (igst.signum() > 0) {
            addCredit(
                    journalId,
                    igstAccount,
                    igst,
                    "Output IGST - " + invoice.getInvoiceNumber()
            );
        }

        journalEntryService.post(journalId, creatorId);
    }

    @Transactional
    public void reverseInvoice(Invoice invoice, UUID creatorId) {
        if (invoice == null || invoice.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted invoice is required for accounting reversal."
            );
        }

        journalEntryRepository
                .findBySourceTypeAndSourceId(SOURCE_TYPE, invoice.getId())
                .ifPresent(original -> {
                    var reversal = journalEntryService.reverse(
                            original.getId(),
                            new ReverseJournalRequest(
                                    LocalDate.now(INDIA_ZONE),
                                    "Void customer invoice " + invoice.getInvoiceNumber()
                            ),
                            creatorId
                    );

                    // The generic reversal API intentionally creates a draft.
                    // Invoice voiding requires the reversal to be posted atomically.
                    journalEntryService.post(reversal.id(), creatorId);
                });
    }

    private ChartOfAccount requireActiveAccount(String accountCode) {
        ChartOfAccount account = chartOfAccountRepository
                .findByAccountCode(accountCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Required accounting account " + accountCode
                                + " was not found."
                ));

        if (!account.isActive()) {
            throw new ResourceConflictException(
                    "Required accounting account " + accountCode
                            + " is inactive."
            );
        }

        return account;
    }

    private void addDebit(
            UUID journalId,
            ChartOfAccount account,
            BigDecimal amount,
            String description
    ) {
        journalEntryService.addLine(
                journalId,
                new AddJournalLineRequest(
                        account.getId(),
                        amount,
                        ZERO,
                        description
                )
        );
    }

    private void addCredit(
            UUID journalId,
            ChartOfAccount account,
            BigDecimal amount,
            String description
    ) {
        journalEntryService.addLine(
                journalId,
                new AddJournalLineRequest(
                        account.getId(),
                        ZERO,
                        amount,
                        description
                )
        );
    }

    private BigDecimal amountOrZero(BigDecimal amount) {
        return amount == null ? ZERO : amount;
    }
}
