package com.hardwarestore.erp.payment.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.JournalEntry;
import com.hardwarestore.erp.accounting.entity.PaymentMethod;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.JournalEntryRepository;
import com.hardwarestore.erp.accounting.repository.PaymentMethodRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.payables.entity.SupplierCreditRefund;
import com.hardwarestore.erp.payment.entity.CustomerPayment;
import com.hardwarestore.erp.payment.entity.InvoicePayment;
import com.hardwarestore.erp.payment.entity.PaymentAllocation;
import com.hardwarestore.erp.payables.entity.SupplierBillPayment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class PaymentAccountingService {

    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private static final String CUSTOMER_RECEIPT = "CUSTOMER_RECEIPT";
    private static final String RECEIPT_ALLOCATION =
            "CUSTOMER_RECEIPT_ALLOCATION";
    private static final String INVOICE_PAYMENT = "INVOICE_PAYMENT";

    private final ShopSettingsRepository shopSettingsRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final ChartOfAccountRepository chartOfAccountRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final JournalEntryService journalEntryService;

    public PaymentAccountingService(
            ShopSettingsRepository shopSettingsRepository,
            PaymentMethodRepository paymentMethodRepository,
            ChartOfAccountRepository chartOfAccountRepository,
            JournalEntryRepository journalEntryRepository,
            JournalEntryService journalEntryService
    ) {
        this.shopSettingsRepository = shopSettingsRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.journalEntryService = journalEntryService;
    }

    @Transactional
    public void postCustomerReceipt(CustomerPayment payment) {
        if (payment == null || payment.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted customer payment is required."
            );
        }

        if (!"RECEIPT".equals(payment.getPaymentType())) {
            throw new ResourceConflictException(
                    "Only customer receipts can be posted by this workflow."
            );
        }

        LocalDate receiptDate = indiaDate(
                payment.getReceivedAt(), "Customer receipt date"
        );

        ShopSettings settings = getSettings();
        if (!isEligibleForPosting(settings, receiptDate)) {
            return;
        }

        ChartOfAccount settlementAccount =
                requireSettlementAccount(payment.getPaymentMethod());
        ChartOfAccount customerAdvances = requireActiveAccount("2300");

        createAndPost(
                receiptDate,
                "Customer receipt " + payment.getId(),
                CUSTOMER_RECEIPT,
                payment.getId(),
                payment.getRecordedBy().getId(),
                settlementAccount,
                customerAdvances,
                payment.getAmount()
        );
    }

    @Transactional
    public void postReceiptAllocation(PaymentAllocation allocation) {
        if (allocation == null || allocation.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted payment allocation is required."
            );
        }

        CustomerPayment payment = allocation.getPayment();

        if (payment == null || !"RECEIPT".equals(payment.getPaymentType())) {
            throw new ResourceConflictException(
                    "An allocation must belong to a customer receipt."
            );
        }

        LocalDate receiptDate = indiaDate(
                payment.getReceivedAt(), "Original receipt date"
        );

        LocalDate allocationDate = indiaDate(
                allocation.getCreatedAt(), "Allocation date"
        );

        ShopSettings settings = getSettings();

        if (!isEligibleForPosting(settings, receiptDate)
                || !isEligibleForPosting(settings, allocationDate)) {
            return;
        }

        JournalEntry receiptJournal = journalEntryRepository
                .findBySourceTypeAndSourceId(
                        CUSTOMER_RECEIPT, payment.getId()
                )
                .orElseThrow(() -> new ResourceConflictException(
                        "The original customer receipt has no accounting "
                                + "journal. Its allocation cannot be posted."
                ));

        if (receiptJournal.getStatus() != JournalEntry.JournalStatus.POSTED) {
            throw new ResourceConflictException(
                    "The original customer receipt journal is not posted."
            );
        }

        ChartOfAccount customerAdvances = requireActiveAccount("2300");
        ChartOfAccount receivable = requireActiveAccount("1100");

        createAndPost(
                allocationDate,
                "Customer receipt allocation "
                        + allocation.getId()
                        + " to invoice "
                        + allocation.getInvoice().getInvoiceNumber(),
                RECEIPT_ALLOCATION,
                allocation.getId(),
                payment.getRecordedBy().getId(),
                customerAdvances,
                receivable,
                allocation.getAmount()
        );
    }

    @Transactional
    public void postInvoicePayment(InvoicePayment payment) {
        if (payment == null || payment.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted invoice payment is required."
            );
        }

        LocalDate paymentDate = indiaDate(
                payment.getReceivedAt(), "Invoice payment date"
        );

        ShopSettings settings = getSettings();
        if (!isEligibleForPosting(settings, paymentDate)) {
            return;
        }

        ChartOfAccount settlementAccount =
                requireSettlementAccount(payment.getPaymentMethod());
        ChartOfAccount receivable = requireActiveAccount("1100");

        createAndPost(
                paymentDate,
                "Invoice payment "
                        + payment.getId()
                        + " for "
                        + payment.getInvoice().getInvoiceNumber(),
                INVOICE_PAYMENT,
                payment.getId(),
                payment.getReceivedBy().getId(),
                settlementAccount,
                receivable,
                payment.getAmount()
        );
    }


    @Transactional
    public void postSupplierBillPayment(SupplierBillPayment payment) {
        if (payment == null || payment.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted supplier bill payment is required."
            );
        }

        LocalDate paymentDate = indiaDate(
                payment.getPaidAt(), "Supplier bill payment date"
        );

        ShopSettings settings = getSettings();
        if (!isEligibleForPosting(settings, paymentDate)) {
            return;
        }

        ChartOfAccount payable = requireActiveAccount("2000");
        ChartOfAccount settlementAccount =
                requireSettlementAccount(payment.getPaymentMethod());

        createAndPost(
                paymentDate,
                "Supplier bill payment " + payment.getId(),
                "SUPPLIER_BILL_PAYMENT",
                payment.getId(),
                payment.getRecordedBy().getId(),
                payable,
                settlementAccount,
                payment.getAmount()
        );
    }

    @Transactional
    public void postSupplierCreditRefund(SupplierCreditRefund refund) {
        if (refund == null || refund.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted supplier credit refund is required."
            );
        }

        LocalDate refundDate = indiaDate(
                refund.getRefundedAt(), "Supplier credit refund date"
        );

        ShopSettings settings = getSettings();
        if (!isEligibleForPosting(settings, refundDate)) {
            return;
        }

        ChartOfAccount settlementAccount =
                requireSettlementAccount(refund.getPaymentMethod());
        ChartOfAccount payable = requireActiveAccount("2000");

        createAndPost(
                refundDate,
                "Supplier credit refund " + refund.getId(),
                "SUPPLIER_CREDIT_REFUND",
                refund.getId(),
                refund.getRecordedBy().getId(),
                settlementAccount,
                payable,
                refund.getAmount()
        );
    }

    private ShopSettings getSettings() {
        return shopSettingsRepository.findSingletonForUpdate()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Shop settings have not been configured."
                ));
    }

    private boolean isEligibleForPosting(
            ShopSettings settings,
            LocalDate transactionDate
    ) {
        if (!settings.isAccountingEnabled()) {
            return false;
        }

        LocalDate goLiveDate = settings.getAccountingGoLiveDate();

        if (goLiveDate == null) {
            throw new ResourceConflictException(
                    "Accounting is enabled but its go-live date is missing."
            );
        }

        return !transactionDate.isBefore(goLiveDate);
    }

    private ChartOfAccount requireSettlementAccount(String methodCode) {
        PaymentMethod method = paymentMethodRepository
                .findByMethodCode(methodCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Payment method " + methodCode
                                + " has no accounting configuration."
                ));

        if (!method.isActive()) {
            throw new ResourceConflictException(
                    "Payment method " + methodCode + " is inactive."
            );
        }

        ChartOfAccount account = method.getSettlementAccount();

        if (account == null || !account.isActive()) {
            throw new ResourceConflictException(
                    "Payment method " + methodCode
                            + " has no active settlement account."
            );
        }

        return account;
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

    private void createAndPost(
            LocalDate journalDate,
            String description,
            String sourceType,
            UUID sourceId,
            UUID creatorId,
            ChartOfAccount debitAccount,
            ChartOfAccount creditAccount,
            BigDecimal amount
    ) {
        if (amount == null || amount.signum() <= 0) {
            throw new ResourceConflictException(
                    "Payment amount must be positive for accounting posting."
            );
        }

        BigDecimal normalizedAmount =
                amount.setScale(2, java.math.RoundingMode.UNNECESSARY);

        var journal = journalEntryService.createDraft(
                new CreateJournalRequest(
                        journalDate,
                        description,
                        sourceType,
                        sourceId
                ),
                creatorId
        );

        UUID journalId = journal.id();

        journalEntryService.addLine(
                journalId,
                new AddJournalLineRequest(
                        debitAccount.getId(),
                        normalizedAmount,
                        ZERO,
                        description
                )
        );

        journalEntryService.addLine(
                journalId,
                new AddJournalLineRequest(
                        creditAccount.getId(),
                        ZERO,
                        normalizedAmount,
                        description
                )
        );

        journalEntryService.post(journalId, creatorId);
    }

    private LocalDate indiaDate(Instant timestamp, String fieldName) {
        if (timestamp == null) {
            throw new ResourceConflictException(
                    fieldName + " is required for accounting posting."
            );
        }

        return timestamp.atZone(INDIA_ZONE).toLocalDate();
    }
}
