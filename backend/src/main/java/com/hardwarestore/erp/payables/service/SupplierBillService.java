
package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.payables.dto.*;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillItem;
import com.hardwarestore.erp.payables.repository.SupplierBillItemRepository;
import com.hardwarestore.erp.payables.repository.SupplierBillRepository;
import com.hardwarestore.erp.payables.repository.SupplierReturnLineRepository;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import com.hardwarestore.erp.purchase.repository.GoodsReceiptItemRepository;
import com.hardwarestore.erp.supplier.entity.Supplier;
import com.hardwarestore.erp.supplier.repository.SupplierRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class SupplierBillService {

    private final SupplierRepository supplierRepository;
    private final AppUserRepository userRepository;
    private final GoodsReceiptItemRepository receiptItemRepository;
    private final SupplierBillRepository billRepository;
    private final SupplierBillItemRepository billItemRepository;
    private final ShopSettingsRepository shopSettingsRepository;
    private final SupplierBillAccountingService supplierBillAccountingService;
    private final SupplierReturnLineRepository supplierReturnLineRepository;

    public SupplierBillService(
            SupplierRepository supplierRepository,
            AppUserRepository userRepository,
            GoodsReceiptItemRepository receiptItemRepository,
            SupplierBillRepository billRepository,
            SupplierBillItemRepository billItemRepository,
            ShopSettingsRepository shopSettingsRepository,
            SupplierBillAccountingService supplierBillAccountingService,
            SupplierReturnLineRepository supplierReturnLineRepository) {

        this.supplierRepository = supplierRepository;
        this.userRepository = userRepository;
        this.receiptItemRepository = receiptItemRepository;
        this.billRepository = billRepository;
        this.billItemRepository = billItemRepository;
        this.shopSettingsRepository = shopSettingsRepository;
        this.supplierBillAccountingService = supplierBillAccountingService;
        this.supplierReturnLineRepository = supplierReturnLineRepository;
    }

    @Transactional
    public SupplierBillResponse createDraft(
            CreateSupplierBillRequest request,
            String username) {

        if (request.dueDate().isBefore(request.billDate())) {
            throw new ResourceConflictException(
                    "Supplier bill due date cannot be before bill date");
        }

        Supplier supplier = supplierRepository
                .findByIdAndActiveTrue(request.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active supplier not found: " + request.supplierId()));

        String invoiceNumber = request.supplierInvoiceNumber().trim();

        if (billRepository.existsBySupplierIdAndSupplierInvoiceNumberIgnoreCase(
                supplier.getId(), invoiceNumber)) {
            throw new ResourceConflictException(
                    "Supplier invoice number already exists for this supplier");
        }

        AppUser user = userRepository.findById(UUID.fromString(username))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        SupplierBill bill = SupplierBill.create(
                supplier,
                invoiceNumber,
                request.billDate(),
                request.dueDate(),
                request.notes(),
                user);

        bill = billRepository.saveAndFlush(bill);

        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);
        BigDecimal taxTotal = BigDecimal.ZERO.setScale(2);
        BigDecimal grandTotal = BigDecimal.ZERO.setScale(2);

        Set<UUID> receiptItemIds = new HashSet<>();

        for (SupplierBillLineRequest line : request.items().stream()
                .sorted(Comparator.comparing(
                        SupplierBillLineRequest::goodsReceiptItemId))
                .toList()) {

            if (!receiptItemIds.add(line.goodsReceiptItemId())) {
                throw new ResourceConflictException(
                        "A goods receipt item cannot appear twice on the same bill");
            }

            GoodsReceiptItem receiptItem = receiptItemRepository
                    .findByIdForUpdate(line.goodsReceiptItemId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Goods receipt item not found: "
                                    + line.goodsReceiptItemId()));

            if (!supplier.getId().equals(
                    receiptItem.getGoodsReceipt().getPurchaseOrder()
                            .getSupplier().getId())) {
                throw new ResourceConflictException(
                        "Goods receipt item belongs to a different supplier");
            }

            BigDecimal previouslyBilled =
                    billItemRepository.sumNonVoidedBilledQuantity(
                            receiptItem.getId());

            if (previouslyBilled == null) {
                previouslyBilled = BigDecimal.ZERO;
            }

            BigDecimal approvedUnbilledReturns =
                    supplierReturnLineRepository
                            .sumApprovedUnbilledQuantityByReceiptItemId(
                                    receiptItem.getId());

            if (approvedUnbilledReturns == null) {
                approvedUnbilledReturns = BigDecimal.ZERO;
            }

            BigDecimal remainingQuantity = receiptItem
                    .getReceivedQuantity()
                    .subtract(previouslyBilled)
                    .subtract(approvedUnbilledReturns);

            if (line.billedQuantity().compareTo(remainingQuantity) > 0) {
                throw new ResourceConflictException(
                        "Billed quantity exceeds the remaining unbilled "
                                + "received quantity of "
                                + remainingQuantity);
            }

            BigDecimal quantity = line.billedQuantity()
                    .setScale(3, RoundingMode.UNNECESSARY);

            BigDecimal unitCost = line.unitCost()
                    .setScale(2, RoundingMode.UNNECESSARY);

            BigDecimal gstRate = line.gstRate()
                    .setScale(2, RoundingMode.UNNECESSARY);

            BigDecimal taxable = quantity.multiply(unitCost)
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal tax = taxable.multiply(gstRate)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);

            BigDecimal lineTotal = taxable.add(tax)
                    .setScale(2, RoundingMode.HALF_UP);

            SupplierBillItem billItem = SupplierBillItem.create(
                    bill,
                    receiptItem,
                    quantity,
                    unitCost,
                    gstRate,
                    taxable,
                    tax,
                    lineTotal);

            billItemRepository.save(billItem);

            subtotal = subtotal.add(taxable);
            taxTotal = taxTotal.add(tax);
            grandTotal = grandTotal.add(lineTotal);
        }

        bill.updateTotals(
                subtotal.setScale(2, RoundingMode.HALF_UP),
                taxTotal.setScale(2, RoundingMode.HALF_UP),
                grandTotal.setScale(2, RoundingMode.HALF_UP));

        bill = billRepository.saveAndFlush(bill);

        return toResponse(bill);
    }

    @Transactional(readOnly = true)
    public Page<SupplierBillResponse> search(
            String status,
            UUID supplierId,
            Pageable pageable) {

        String normalizedStatus = status == null || status.isBlank()
                ? null
                : status.trim().toUpperCase();

        return billRepository
                .search(normalizedStatus, supplierId, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public SupplierBillDetailResponse getDetail(UUID billId) {

        SupplierBill bill = billRepository.findById(billId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier bill not found: " + billId));

        var items = billItemRepository
                .findBySupplierBillId(billId)
                .stream()
                .map(item -> new SupplierBillItemResponse(
                        item.getId(),
                        item.getGoodsReceiptItem().getId(),
                        item.getProductNameSnapshot(),
                        item.getSkuSnapshot(),
                        item.getBilledQuantity(),
                        item.getUnitCost(),
                        item.getGstRate(),
                        item.getTaxableAmount(),
                        item.getTaxAmount(),
                        item.getLineTotal()))
                .toList();

        return new SupplierBillDetailResponse(
                bill.getId(),
                bill.getSupplier().getId(),
                bill.getSupplier().getName(),
                bill.getSupplierInvoiceNumber(),
                bill.getBillDate(),
                bill.getDueDate(),
                bill.getStatus(),
                bill.getSubtotal(),
                bill.getTaxTotal(),
                bill.getGrandTotal(),
                bill.getNotes(),
                items);
    }

    @Transactional
    public SupplierBillResponse issue(UUID billId) {

        var billItems = billItemRepository.findBySupplierBillId(billId);

        if (billItems.isEmpty()) {
            throw new ResourceConflictException(
                    "Supplier bill must contain at least one line");
        }

        var orderedReceiptItems = billItems.stream()
                .map(SupplierBillItem::getGoodsReceiptItem)
                .distinct()
                .sorted(Comparator.comparing(GoodsReceiptItem::getId))
                .toList();

        // Lock receipt items in deterministic order.
        for (GoodsReceiptItem receiptItem : orderedReceiptItems) {
            receiptItemRepository.findByIdForUpdate(receiptItem.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Goods receipt item not found: "
                                    + receiptItem.getId()));
        }

        // Revalidate billed and approved unbilled-return quantities.
        for (GoodsReceiptItem receiptItem : orderedReceiptItems) {

            BigDecimal billedQuantity =
                    billItemRepository.sumNonVoidedBilledQuantity(
                            receiptItem.getId());

            if (billedQuantity == null) {
                billedQuantity = BigDecimal.ZERO;
            }

            BigDecimal approvedUnbilledReturns =
                    supplierReturnLineRepository
                            .sumApprovedUnbilledQuantityByReceiptItemId(
                                    receiptItem.getId());

            if (approvedUnbilledReturns == null) {
                approvedUnbilledReturns = BigDecimal.ZERO;
            }

            if (billedQuantity.add(approvedUnbilledReturns)
                    .compareTo(receiptItem.getReceivedQuantity()) > 0) {

                throw new ResourceConflictException(
                        "Supplier bill cannot be issued because billed and "
                                + "approved unbilled-return quantities exceed "
                                + "the received quantity for receipt item "
                                + receiptItem.getId());
            }
        }

        SupplierBill bill = billRepository.findByIdForUpdate(billId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier bill not found: " + billId));

        ShopSettings settings = shopSettingsRepository
                .findSingletonForUpdate()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Shop settings have not been configured."));

        SupplierBill.GstTreatment gstTreatment;

        if (bill.getTaxTotal().signum() == 0) {
            gstTreatment = SupplierBill.GstTreatment.NOT_APPLICABLE;
        } else {
            String shopState = normalizeStateCode(settings.getStateCode());
            String supplierState =
                    normalizeStateCode(bill.getSupplier().getStateCode());

            if (shopState == null || supplierState == null) {
                throw new ResourceConflictException(
                        "Valid shop and supplier state codes are required "
                                + "to issue a taxable supplier bill.");
            }

            gstTreatment = shopState.equals(supplierState)
                    ? SupplierBill.GstTreatment.INTRA_STATE
                    : SupplierBill.GstTreatment.INTER_STATE;
        }

        bill.issue(gstTreatment);

        billRepository.saveAndFlush(bill);

        supplierBillAccountingService.postSupplierBill(bill);

        return toResponse(bill);
    }

    @Transactional
    public SupplierBillResponse voidDraft(UUID billId) {

        SupplierBill bill = billRepository.findByIdForUpdate(billId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier bill not found: " + billId));

        bill.voidBill();

        return toResponse(billRepository.saveAndFlush(bill));
    }

    private String normalizeStateCode(String stateCode) {
        if (stateCode == null || !stateCode.trim().matches("\\d{2}")) {
            return null;
        }
        return stateCode.trim();
    }

    private SupplierBillResponse toResponse(SupplierBill bill) {

        return new SupplierBillResponse(
                bill.getId(),
                bill.getSupplier().getId(),
                bill.getSupplier().getName(),
                bill.getSupplierInvoiceNumber(),
                bill.getBillDate(),
                bill.getDueDate(),
                bill.getStatus(),
                bill.getSubtotal(),
                bill.getTaxTotal(),
                bill.getGrandTotal());
    }
}
