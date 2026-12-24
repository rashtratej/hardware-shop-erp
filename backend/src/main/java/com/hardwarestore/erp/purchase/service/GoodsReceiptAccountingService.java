package com.hardwarestore.erp.purchase.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.purchase.entity.GoodsReceipt;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class GoodsReceiptAccountingService {

    private static final String GOODS_RECEIPT = "GOODS_RECEIPT";
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final ShopSettingsRepository shopSettingsRepository;
    private final ChartOfAccountRepository chartOfAccountRepository;
    private final JournalEntryService journalEntryService;

    public GoodsReceiptAccountingService(
            ShopSettingsRepository shopSettingsRepository,
            ChartOfAccountRepository chartOfAccountRepository,
            JournalEntryService journalEntryService) {
        this.shopSettingsRepository = shopSettingsRepository;
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.journalEntryService = journalEntryService;
    }

    @Transactional
    public void postGoodsReceipt(
            GoodsReceipt receipt,
            List<GoodsReceiptItem> items) {

        if (receipt == null || receipt.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted goods receipt is required.");
        }

        if (items == null || items.isEmpty()) {
            throw new ResourceConflictException(
                    "Goods receipt must contain items for accounting.");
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

        if (receipt.getReceiptDate().isBefore(
                settings.getAccountingGoLiveDate())) {
            return;
        }

        BigDecimal inventoryValue = BigDecimal.ZERO;

        for (GoodsReceiptItem item : items) {
            BigDecimal lineValue = item.getReceivedQuantity()
                    .multiply(item.getPurchaseOrderItem().getUnitCost())
                    .setScale(2, RoundingMode.HALF_UP);

            inventoryValue = inventoryValue.add(lineValue);
        }

        inventoryValue = inventoryValue.setScale(2, RoundingMode.HALF_UP);

        // Zero-cost receipts have no monetary journal value.
        if (inventoryValue.signum() == 0) {
            return;
        }

        ChartOfAccount inventory = requireActiveAccount("1200");
        ChartOfAccount grni = requireActiveAccount("2100");

        String description =
                "Goods receipt " + receipt.getReceiptNumber();

        var journal = journalEntryService.createDraft(
                new CreateJournalRequest(
                        receipt.getReceiptDate(),
                        description,
                        GOODS_RECEIPT,
                        receipt.getId()),
                receipt.getReceivedBy());

        journalEntryService.addLine(
                journal.id(),
                new AddJournalLineRequest(
                        inventory.getId(),
                        inventoryValue,
                        ZERO,
                        description));

        journalEntryService.addLine(
                journal.id(),
                new AddJournalLineRequest(
                        grni.getId(),
                        ZERO,
                        inventoryValue,
                        description));

        journalEntryService.post(
                journal.id(),
                receipt.getReceivedBy());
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
