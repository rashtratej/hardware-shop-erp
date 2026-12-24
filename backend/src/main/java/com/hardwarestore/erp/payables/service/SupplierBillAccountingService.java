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
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillItem;
import com.hardwarestore.erp.payables.repository.SupplierBillItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class SupplierBillAccountingService {

    private static final String SUPPLIER_BILL = "SUPPLIER_BILL";
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal TWO = new BigDecimal("2");

    private final ShopSettingsRepository shopSettingsRepository;
    private final ChartOfAccountRepository chartOfAccountRepository;
    private final SupplierBillItemRepository billItemRepository;
    private final JournalEntryService journalEntryService;

    public SupplierBillAccountingService(
            ShopSettingsRepository shopSettingsRepository,
            ChartOfAccountRepository chartOfAccountRepository,
            SupplierBillItemRepository billItemRepository,
            JournalEntryService journalEntryService) {
        this.shopSettingsRepository = shopSettingsRepository;
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.billItemRepository = billItemRepository;
        this.journalEntryService = journalEntryService;
    }

    @Transactional
    public void postSupplierBill(SupplierBill bill) {
        if (bill == null || bill.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted supplier bill is required.");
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

        if (bill.getBillDate().isBefore(settings.getAccountingGoLiveDate())) {
            return;
        }

        List<SupplierBillItem> items =
                billItemRepository.findBySupplierBillId(bill.getId());

        if (items.isEmpty()) {
            throw new ResourceConflictException(
                    "Supplier bill must contain items for accounting.");
        }

        BigDecimal grniValue = ZERO;
        BigDecimal taxableValue = ZERO;

        for (SupplierBillItem item : items) {
            BigDecimal baselineLine = item.getBilledQuantity()
                    .multiply(
                            item.getGoodsReceiptItem()
                                    .getPurchaseOrderItem()
                                    .getUnitCost())
                    .setScale(2, RoundingMode.HALF_UP);

            grniValue = grniValue.add(baselineLine);
            taxableValue = taxableValue.add(item.getTaxableAmount());
        }

        grniValue = grniValue.setScale(2, RoundingMode.HALF_UP);
        taxableValue = taxableValue.setScale(2, RoundingMode.HALF_UP);

        BigDecimal taxTotal = bill.getTaxTotal()
                .setScale(2, RoundingMode.UNNECESSARY);

        BigDecimal grandTotal = bill.getGrandTotal()
                .setScale(2, RoundingMode.UNNECESSARY);

        if (taxableValue.compareTo(bill.getSubtotal()) != 0) {
            throw new ResourceConflictException(
                    "Supplier bill item taxable totals do not match bill subtotal.");
        }

        if (taxTotal.signum() < 0 || grandTotal.signum() <= 0) {
            throw new ResourceConflictException(
                    "Supplier bill accounting totals are invalid.");
        }

        BigDecimal variance = taxableValue.subtract(grniValue)
                .setScale(2, RoundingMode.HALF_UP);

        ChartOfAccount grni = requireActiveAccount("2100");
        ChartOfAccount accountsPayable = requireActiveAccount("2000");

        ChartOfAccount purchasePriceVariance = null;
        if (variance.signum() != 0) {
            purchasePriceVariance = requireActiveAccount("5010");
        }

        ChartOfAccount inputCgst = null;
        ChartOfAccount inputSgst = null;
        ChartOfAccount inputIgst = null;

        if (taxTotal.signum() > 0) {
            SupplierBill.GstTreatment treatment = bill.getGstTreatment();

            if (treatment == null
                    || treatment == SupplierBill.GstTreatment.NOT_APPLICABLE) {
                throw new ResourceConflictException(
                        "A taxable supplier bill must have a valid GST treatment.");
            }

            if (treatment == SupplierBill.GstTreatment.INTRA_STATE) {
                inputCgst = requireActiveAccount("1300");
                inputSgst = requireActiveAccount("1310");
            } else if (treatment == SupplierBill.GstTreatment.INTER_STATE) {
                inputIgst = requireActiveAccount("1320");
            }
        }

        String description = "Supplier bill "
                + bill.getSupplierInvoiceNumber();

        var journal = journalEntryService.createDraft(
                new CreateJournalRequest(
                        bill.getBillDate(),
                        description,
                        SUPPLIER_BILL,
                        bill.getId()),
                bill.getCreatedBy().getId());

        var journalId = journal.id();
        var creatorId = bill.getCreatedBy().getId();

        addDebit(journalId, grni, grniValue, description);

        if (taxTotal.signum() > 0) {
            if (inputIgst != null) {
                addDebit(journalId, inputIgst, taxTotal, description);
            } else {
                BigDecimal cgst = taxTotal.divide(
                        TWO, 2, RoundingMode.HALF_UP);
                BigDecimal sgst = taxTotal.subtract(cgst)
                        .setScale(2, RoundingMode.HALF_UP);

                addDebit(journalId, inputCgst, cgst, description);
                addDebit(journalId, inputSgst, sgst, description);
            }
        }

        if (variance.signum() > 0) {
            addDebit(
                    journalId,
                    purchasePriceVariance,
                    variance,
                    description);
        }

        addCredit(
                journalId,
                accountsPayable,
                grandTotal,
                description);

        if (variance.signum() < 0) {
            addCredit(
                    journalId,
                    purchasePriceVariance,
                    variance.abs(),
                    description);
        }

        journalEntryService.post(journalId, creatorId);
    }

    private void addDebit(
            java.util.UUID journalId,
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
            java.util.UUID journalId,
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
