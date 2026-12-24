package com.hardwarestore.erp.salesreturn.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class CreditNoteAccountingService {

    private static final String SOURCE_TYPE = "CUSTOMER_CREDIT_NOTE";
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final ShopSettingsRepository settingsRepository;
    private final ChartOfAccountRepository accountRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final JournalEntryService journalService;

    public CreditNoteAccountingService(
            ShopSettingsRepository settingsRepository,
            ChartOfAccountRepository accountRepository,
            JournalEntryRepository journalEntryRepository,
            JournalEntryService journalService
    ) {
        this.settingsRepository = settingsRepository;
        this.accountRepository = accountRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.journalService = journalService;
    }

    @Transactional
    public void postCreditNote(CreditNote creditNote) {
        if (creditNote == null || creditNote.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted credit note is required for accounting posting."
            );
        }

        ShopSettings settings = settingsRepository.findSingletonForUpdate()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Shop settings have not been configured."
                ));

        if (!settings.isAccountingEnabled()) {
            return;
        }

        LocalDate issueDate = creditNote.getIssueDate();
        LocalDate goLiveDate = settings.getAccountingGoLiveDate();

        if (goLiveDate == null) {
            throw new ResourceConflictException(
                    "Accounting is enabled but its go-live date is missing."
            );
        }

        if (issueDate.isBefore(goLiveDate)) {
            return;
        }

        if (!"ISSUED".equals(creditNote.getStatus())) {
            throw new ResourceConflictException(
                    "Only issued credit notes can be posted to accounting."
            );
        }

        if (journalEntryRepository.findBySourceTypeAndSourceId(
                SOURCE_TYPE, creditNote.getId()).isPresent()) {
            throw new ResourceConflictException(
                    "This credit note already has an accounting journal."
            );
        }

        BigDecimal taxable = amount(creditNote.getTaxableTotal());
        BigDecimal cgst = amount(creditNote.getCgstTotal());
        BigDecimal sgst = amount(creditNote.getSgstTotal());
        BigDecimal igst = amount(creditNote.getIgstTotal());
        BigDecimal grandTotal = amount(creditNote.getGrandTotal());

        if (taxable.signum() < 0
                || cgst.signum() < 0
                || sgst.signum() < 0
                || igst.signum() < 0
                || grandTotal.signum() <= 0) {
            throw new ResourceConflictException(
                    "Credit note accounting amounts are invalid."
            );
        }

        BigDecimal calculatedTotal = taxable.add(cgst).add(sgst).add(igst);

        if (calculatedTotal.compareTo(grandTotal) != 0) {
            throw new ResourceConflictException(
                    "Credit note total does not match its taxable and GST amounts."
            );
        }

        UUID issuerId = creditNote.getIssuedBy().getId();

        ChartOfAccount receivable = requireActiveAccount("1100");
        ChartOfAccount salesReturns = requireActiveAccount("4010");

        ChartOfAccount cgstAccount =
                cgst.signum() > 0 ? requireActiveAccount("2200") : null;
        ChartOfAccount sgstAccount =
                sgst.signum() > 0 ? requireActiveAccount("2210") : null;
        ChartOfAccount igstAccount =
                igst.signum() > 0 ? requireActiveAccount("2220") : null;

        String description =
                "Customer credit note " + creditNote.getCreditNoteNumber();

        var journal = journalService.createDraft(
                new CreateJournalRequest(
                        issueDate,
                        description,
                        SOURCE_TYPE,
                        creditNote.getId()
                ),
                issuerId
        );

        UUID journalId = journal.id();

        addDebit(
                journalId,
                salesReturns,
                taxable,
                "Sales returns - " + creditNote.getCreditNoteNumber()
        );

        addCredit(
                journalId,
                receivable,
                grandTotal,
                "Accounts receivable - " + creditNote.getCreditNoteNumber()
        );

        addDebit(
                journalId,
                cgstAccount,
                cgst,
                "Output CGST reversal - " + creditNote.getCreditNoteNumber()
        );

        addDebit(
                journalId,
                sgstAccount,
                sgst,
                "Output SGST reversal - " + creditNote.getCreditNoteNumber()
        );

        addDebit(
                journalId,
                igstAccount,
                igst,
                "Output IGST reversal - " + creditNote.getCreditNoteNumber()
        );

        journalService.post(journalId, issuerId);
    }

    private ChartOfAccount requireActiveAccount(String code) {
        ChartOfAccount account = accountRepository.findByAccountCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Required accounting account " + code + " was not found."
                ));

        if (!account.isActive()) {
            throw new ResourceConflictException(
                    "Required accounting account " + code + " is inactive."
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
        if (amount.signum() <= 0) {
            return;
        }

        journalService.addLine(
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
        if (amount.signum() <= 0) {
            return;
        }

        journalService.addLine(
                journalId,
                new AddJournalLineRequest(
                        account.getId(),
                        ZERO,
                        amount,
                        description
                )
        );
    }

    private BigDecimal amount(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
