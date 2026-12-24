package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.payables.entity.SupplierReturn;
import com.hardwarestore.erp.payables.entity.SupplierReturnLine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

@Service
public class SupplierReturnAccountingService {

    private static final String SUPPLIER_RETURN = "SUPPLIER_RETURN";
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final ShopSettingsRepository shopSettingsRepository;
    private final ChartOfAccountRepository chartOfAccountRepository;
    private final JournalEntryService journalEntryService;

    public SupplierReturnAccountingService(
            ShopSettingsRepository shopSettingsRepository,
            ChartOfAccountRepository chartOfAccountRepository,
            JournalEntryService journalEntryService) {
        this.shopSettingsRepository = shopSettingsRepository;
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.journalEntryService = journalEntryService;
    }

    @Transactional
    public void postSupplierReturn(
            SupplierReturn supplierReturn,
            List<SupplierReturnLine> lines,
            UUID approverId) {

        if (supplierReturn == null || supplierReturn.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted supplier return is required.");
        }

        if (lines == null || lines.isEmpty()) {
            throw new ResourceConflictException(
                    "Supplier return must contain lines for accounting.");
        }

        if (approverId == null) {
            throw new IllegalArgumentException(
                    "Supplier return approver is required.");
        }

        ShopSettings settings = shopSettingsRepository
                .findSingletonForUpdate()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Shop settings have not been configured."));

        if (!settings.isAccountingEnabled()) {
            return;
        }

        if (settings.getAccountingGoLiveDate() == null) {
            throw new ResourceConflictException(
                    "Accounting is enabled but its go-live date is missing.");
        }

        if (supplierReturn.getReturnDate()
                .isBefore(settings.getAccountingGoLiveDate())) {
            return;
        }

        BigDecimal grniReversal = ZERO;
        BigDecimal inventoryValue = ZERO;
        BigDecimal taxableCredit = ZERO;
        BigDecimal cgstCredit = ZERO;
        BigDecimal sgstCredit = ZERO;
        BigDecimal igstCredit = ZERO;

        for (SupplierReturnLine line : lines) {
            grniReversal = grniReversal.add(
                    line.getGrniReversalAmount());

            inventoryValue = inventoryValue.add(
                    line.getInventoryValue());

            taxableCredit = taxableCredit.add(
                    line.getTaxableCreditAmount());

            cgstCredit = cgstCredit.add(
                    line.getCgstCreditAmount());

            sgstCredit = sgstCredit.add(
                    line.getSgstCreditAmount());

            igstCredit = igstCredit.add(
                    line.getIgstCreditAmount());
        }

        grniReversal = money(grniReversal);
        inventoryValue = money(inventoryValue);
        taxableCredit = money(taxableCredit);
        cgstCredit = money(cgstCredit);
        sgstCredit = money(sgstCredit);
        igstCredit = money(igstCredit);

        BigDecimal taxCredit = money(
                cgstCredit.add(sgstCredit).add(igstCredit));

        BigDecimal supplierCredit = money(
                taxableCredit.add(taxCredit));

        if (grniReversal.signum() < 0
                || inventoryValue.signum() < 0
                || taxableCredit.signum() < 0
                || taxCredit.signum() < 0) {
            throw new ResourceConflictException(
                    "Supplier return accounting amounts cannot be negative.");
        }

        requireHeaderMatch(
                "GRNI reversal",
                supplierReturn.getGrniReversalTotal(),
                grniReversal
        );

        requireHeaderMatch(
                "Inventory value",
                supplierReturn.getInventoryValueTotal(),
                inventoryValue
        );

        requireHeaderMatch(
                "Taxable credit",
                supplierReturn.getTaxableCreditTotal(),
                taxableCredit
        );

        requireHeaderMatch(
                "CGST credit",
                supplierReturn.getCgstCreditTotal(),
                cgstCredit
        );

        requireHeaderMatch(
                "SGST credit",
                supplierReturn.getSgstCreditTotal(),
                sgstCredit
        );

        requireHeaderMatch(
                "IGST credit",
                supplierReturn.getIgstCreditTotal(),
                igstCredit
        );

        requireHeaderMatch(
                "Supplier credit",
                supplierReturn.getCreditTotal(),
                supplierCredit
        );

        BigDecimal variance = money(
                grniReversal.add(taxableCredit)
                        .subtract(inventoryValue));


        if (grniReversal.signum() == 0
                && supplierCredit.signum() == 0
                && inventoryValue.signum() == 0) {
            return;
        }

        ChartOfAccount grni = grniReversal.signum() > 0
                ? requireActiveAccount("2100")
                : null;

        ChartOfAccount accountsPayable = supplierCredit.signum() > 0
                ? requireActiveAccount("2000")
                : null;

        ChartOfAccount inventory = inventoryValue.signum() > 0
                ? requireActiveAccount("1200")
                : null;

        ChartOfAccount inputCgst = cgstCredit.signum() > 0
                ? requireActiveAccount("1300")
                : null;

        ChartOfAccount inputSgst = sgstCredit.signum() > 0
                ? requireActiveAccount("1310")
                : null;

        ChartOfAccount inputIgst = igstCredit.signum() > 0
                ? requireActiveAccount("1320")
                : null;

        ChartOfAccount purchasePriceVariance = variance.signum() != 0
                ? requireActiveAccount("5010")
                : null;

        String description = "Supplier return "
                + supplierReturn.getReturnNumber();

        var journal = journalEntryService.createDraft(
                new CreateJournalRequest(
                        supplierReturn.getReturnDate(),
                        description,
                        SUPPLIER_RETURN,
                        supplierReturn.getId()),
                supplierReturn.getCreatedBy().getId());

        UUID journalId = journal.id();

        addDebit(journalId, grni, grniReversal, description);
        addDebit(journalId, accountsPayable, supplierCredit, description);

        addCredit(journalId, inventory, inventoryValue, description);
        addCredit(journalId, inputCgst, cgstCredit, description);
        addCredit(journalId, inputSgst, sgstCredit, description);
        addCredit(journalId, inputIgst, igstCredit, description);

        if (variance.signum() > 0) {
            addCredit(
                    journalId,
                    purchasePriceVariance,
                    variance,
                    description);
        } else if (variance.signum() < 0) {
            addDebit(
                    journalId,
                    purchasePriceVariance,
                    variance.abs(),
                    description);
        }

        journalEntryService.post(journalId, approverId);
    }

    private void requireHeaderMatch(
            String field,
            BigDecimal headerAmount,
            BigDecimal lineAmount
    ) {
        if (headerAmount == null
                || money(headerAmount).compareTo(lineAmount) != 0) {
            throw new ResourceConflictException(
                    "Supplier return " + field
                            + " total does not match its lines."
            );
        }
    }

    private BigDecimal money(BigDecimal amount) {
        if (amount == null) {
            throw new ResourceConflictException(
                    "Supplier return accounting amount is missing.");
        }

        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private void addDebit(
            UUID journalId,
            ChartOfAccount account,
            BigDecimal amount,
            String description) {

        if (amount == null || amount.signum() <= 0) {
            return;
        }

        journalEntryService.addLine(
                journalId,
                new AddJournalLineRequest(
                        account.getId(),
                        amount.setScale(2, RoundingMode.UNNECESSARY),
                        ZERO,
                        description));
    }

    private void addCredit(
            UUID journalId,
            ChartOfAccount account,
            BigDecimal amount,
            String description) {

        if (amount == null || amount.signum() <= 0) {
            return;
        }

        journalEntryService.addLine(
                journalId,
                new AddJournalLineRequest(
                        account.getId(),
                        ZERO,
                        amount.setScale(2, RoundingMode.UNNECESSARY),
                        description));
    }

    private ChartOfAccount requireActiveAccount(String accountCode) {
        ChartOfAccount account = chartOfAccountRepository
                .findByAccountCode(accountCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Required accounting account " + accountCode
                                + " was not found."));

        if (!account.isActive()) {
            throw new ResourceConflictException(
                    "Required accounting account " + accountCode
                            + " is inactive.");
        }

        return account;
    }
}
