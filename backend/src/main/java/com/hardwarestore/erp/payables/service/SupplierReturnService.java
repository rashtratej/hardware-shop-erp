package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.payables.dto.CreateSupplierReturnRequest;
import com.hardwarestore.erp.payables.dto.SupplierReturnLineRequest;
import com.hardwarestore.erp.payables.dto.SupplierReturnLineResponse;
import com.hardwarestore.erp.payables.dto.SupplierReturnResponse;
import com.hardwarestore.erp.payables.entity.SupplierBillItem;
import com.hardwarestore.erp.payables.entity.SupplierCredit;
import com.hardwarestore.erp.payables.entity.SupplierReturn;
import com.hardwarestore.erp.payables.entity.SupplierReturnLine;
import com.hardwarestore.erp.payables.repository.*;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItemWarehouseAllocation;
import com.hardwarestore.erp.purchase.repository.GoodsReceiptItemRepository;
import com.hardwarestore.erp.purchase.repository.GoodsReceiptItemWarehouseAllocationRepository;
import com.hardwarestore.erp.supplier.entity.Supplier;
import com.hardwarestore.erp.supplier.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hardwarestore.erp.inventory.dto.SupplierReturnAllocation;
import com.hardwarestore.erp.inventory.dto.SupplierReturnCost;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.payables.entity.SupplierCredit;
import com.hardwarestore.erp.payables.repository.SupplierBillRepository;
import com.hardwarestore.erp.payables.repository.SupplierCreditRepository;

import java.math.RoundingMode;
import java.util.LinkedHashMap;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class SupplierReturnService {

    private final SupplierRepository supplierRepository;
    private final AppUserRepository userRepository;
    private final GoodsReceiptItemRepository receiptItemRepository;
    private final GoodsReceiptItemWarehouseAllocationRepository allocationRepository;
    private final SupplierBillItemRepository billItemRepository;
    private final SupplierReturnRepository returnRepository;
    private final SupplierReturnLineRepository returnLineRepository;
    private final SupplierReturnNumberService numberService;
    private final SupplierBillRepository billRepository;
    private final SupplierCreditRepository creditRepository;
    private final InventoryService inventoryService;
    private final SupplierReturnAccountingService accountingService;

    public SupplierReturnService(
            SupplierRepository supplierRepository,
            AppUserRepository userRepository,
            GoodsReceiptItemRepository receiptItemRepository,
            GoodsReceiptItemWarehouseAllocationRepository allocationRepository,
            SupplierBillItemRepository billItemRepository,
            SupplierReturnRepository returnRepository,
            SupplierReturnLineRepository returnLineRepository,
            SupplierReturnNumberService numberService,
            SupplierBillRepository billRepository,
            SupplierCreditRepository creditRepository,
            InventoryService inventoryService,
            SupplierReturnAccountingService accountingService
            ) {

        this.supplierRepository = supplierRepository;
        this.userRepository = userRepository;
        this.receiptItemRepository = receiptItemRepository;
        this.allocationRepository = allocationRepository;
        this.billItemRepository = billItemRepository;
        this.returnRepository = returnRepository;
        this.returnLineRepository = returnLineRepository;
        this.numberService = numberService;
        this.billRepository = billRepository;
        this.creditRepository = creditRepository;
        this.inventoryService = inventoryService;
        this.accountingService = accountingService;

    }

    @Transactional
    public SupplierReturnResponse createDraft(
            CreateSupplierReturnRequest request,
            String username) {

        if (request.returnDate().isAfter(LocalDate.now())) {
            throw new ResourceConflictException(
                    "Supplier return date cannot be in the future");
        }

        Supplier supplier = supplierRepository.findByIdAndActiveTrue(request.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier not found: " + request.supplierId()));

        UUID userId;
        try {
            userId = UUID.fromString(username);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ResourceConflictException(
                    "Authenticated user ID is invalid");
        }

        AppUser user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        List<SupplierReturnLineRequest> orderedLines =
                request.items().stream()
                        .sorted(Comparator
                                .comparing(SupplierReturnLineRequest::goodsReceiptItemId)
                                .thenComparing(
                                        SupplierReturnLineRequest::supplierBillItemId,
                                        Comparator.nullsFirst(Comparator.naturalOrder()))
                                .thenComparing(SupplierReturnLineRequest::warehouseId))
                        .toList();

        Set<String> duplicateKeys = new HashSet<>();
        Set<UUID> receiptItemIds = new HashSet<>();

        for (SupplierReturnLineRequest line : orderedLines) {
            String key = line.goodsReceiptItemId()
                    + ":" + line.supplierBillItemId()
                    + ":" + line.warehouseId();

            if (!duplicateKeys.add(key)) {
                throw new ResourceConflictException(
                        "Duplicate supplier return line for the same receipt, bill and warehouse");
            }

            receiptItemIds.add(line.goodsReceiptItemId());
        }

        Map<UUID, GoodsReceiptItem> receiptItems = new HashMap<>();

        for (UUID receiptItemId : receiptItemIds.stream().sorted().toList()) {
            GoodsReceiptItem receiptItem = receiptItemRepository
                    .findByIdForUpdate(receiptItemId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Goods receipt item not found: " + receiptItemId));

            if (!supplier.getId().equals(
                    receiptItem.getGoodsReceipt()
                            .getPurchaseOrder()
                            .getSupplier()
                            .getId())) {
                throw new ResourceConflictException(
                        "Goods receipt item belongs to a different supplier");
            }

            if (request.returnDate().isBefore(
                    receiptItem.getGoodsReceipt().getReceiptDate())) {
                throw new ResourceConflictException(
                        "Supplier return date cannot be before its goods receipt date");
            }

            receiptItems.put(receiptItemId, receiptItem);
        }

        Map<UUID, List<GoodsReceiptItemWarehouseAllocation>> allocations =
                new HashMap<>();

        for (UUID receiptItemId : receiptItemIds) {
            allocations.put(
                    receiptItemId,
                    allocationRepository
                            .findByGoodsReceiptItemIdOrderByWarehouseCodeAsc(
                                    receiptItemId));
        }

        Map<UUID, BigDecimal> requestedUnbilledByReceipt = new HashMap<>();
        Map<UUID, BigDecimal> requestedBilledByBillItem = new HashMap<>();
        Map<String, BigDecimal> requestedByReceiptWarehouse = new HashMap<>();

        List<PreparedLine> preparedLines = new ArrayList<>();

        for (SupplierReturnLineRequest line : orderedLines) {

            GoodsReceiptItem receiptItem =
                    receiptItems.get(line.goodsReceiptItemId());

            BigDecimal quantity = line.quantity().setScale(
                    3, java.math.RoundingMode.UNNECESSARY);

            GoodsReceiptItemWarehouseAllocation allocation =
                    allocations.get(line.goodsReceiptItemId())
                            .stream()
                            .filter(candidate ->
                                    candidate.getWarehouse().getId()
                                            .equals(line.warehouseId()))
                            .findFirst()
                            .orElseThrow(() -> new ResourceConflictException(
                                    "The selected warehouse was not allocated "
                                            + "to this goods receipt item"));

            if (!allocation.getWarehouse().isActive()) {
                throw new ResourceConflictException(
                        "The selected warehouse is inactive");
            }

            String warehouseKey = line.goodsReceiptItemId()
                    + ":" + line.warehouseId();

            BigDecimal previousWarehouseReturns =
                    returnLineRepository
                            .sumApprovedQuantityByReceiptItemIdAndWarehouseId(
                                    line.goodsReceiptItemId(),
                                    line.warehouseId());

            BigDecimal requestedWarehouseQuantity =
                    requestedByReceiptWarehouse.getOrDefault(
                            warehouseKey, BigDecimal.ZERO);

            BigDecimal availableWarehouseQuantity =
                    allocation.getAllocatedQuantity()
                            .subtract(previousWarehouseReturns)
                            .subtract(requestedWarehouseQuantity);

            if (quantity.compareTo(availableWarehouseQuantity) > 0) {
                throw new ResourceConflictException(
                        "Return quantity exceeds the remaining quantity "
                                + "allocated to the selected warehouse");
            }

            requestedByReceiptWarehouse.merge(
                    warehouseKey, quantity, BigDecimal::add);

            SupplierBillItem billItem = null;

            if (line.supplierBillItemId() != null) {

                billItem = billItemRepository.findById(
                                line.supplierBillItemId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Supplier bill item not found: "
                                        + line.supplierBillItemId()));

                if (!billItem.getGoodsReceiptItem().getId()
                        .equals(receiptItem.getId())) {
                    throw new ResourceConflictException(
                            "Supplier bill item does not belong to this goods receipt item");
                }

                if (!supplier.getId().equals(
                        billItem.getSupplierBill().getSupplier().getId())) {
                    throw new ResourceConflictException(
                            "Supplier bill belongs to a different supplier");
                }

                if (!"ISSUED".equals(
                        billItem.getSupplierBill().getStatus())) {
                    throw new ResourceConflictException(
                            "Only issued supplier bills can be returned as billed goods");
                }

                BigDecimal previouslyReturned =
                        returnLineRepository
                                .sumApprovedQuantityBySupplierBillItemId(
                                        billItem.getId());

                BigDecimal requestedForBill =
                        requestedBilledByBillItem.getOrDefault(
                                billItem.getId(), BigDecimal.ZERO);

                BigDecimal remainingBilledQuantity =
                        billItem.getBilledQuantity()
                                .subtract(previouslyReturned)
                                .subtract(requestedForBill);

                if (quantity.compareTo(remainingBilledQuantity) > 0) {
                    throw new ResourceConflictException(
                            "Return quantity exceeds the remaining billed quantity");
                }

                requestedBilledByBillItem.merge(
                        billItem.getId(), quantity, BigDecimal::add);

            } else {

                BigDecimal billedQuantity =
                        billItemRepository.sumNonVoidedBilledQuantity(
                                receiptItem.getId());

                BigDecimal previouslyReturned =
                        returnLineRepository
                                .sumApprovedUnbilledQuantityByReceiptItemId(
                                        receiptItem.getId());

                BigDecimal requestedForReceipt =
                        requestedUnbilledByReceipt.getOrDefault(
                                receiptItem.getId(), BigDecimal.ZERO);

                BigDecimal remainingUnbilled =
                        receiptItem.getReceivedQuantity()
                                .subtract(billedQuantity)
                                .subtract(previouslyReturned)
                                .subtract(requestedForReceipt);

                if (quantity.compareTo(remainingUnbilled) > 0) {
                    throw new ResourceConflictException(
                            "Return quantity exceeds the remaining unbilled received quantity");
                }

                requestedUnbilledByReceipt.merge(
                        receiptItem.getId(), quantity, BigDecimal::add);
            }

            preparedLines.add(new PreparedLine(
                    receiptItem,
                    billItem,
                    allocation,
                    quantity));
        }

        SupplierReturnNumberService.NumberedDocument number =
                numberService.nextSupplierReturn(request.returnDate());

        SupplierReturn supplierReturn = SupplierReturn.create(
                number.documentNumber(),
                number.financialYear(),
                supplier,
                request.returnDate(),
                request.reason(),
                request.notes(),
                user);

        supplierReturn = returnRepository.saveAndFlush(supplierReturn);

        for (PreparedLine prepared : preparedLines) {
            SupplierReturnLine returnLine = SupplierReturnLine.create(
                    supplierReturn,
                    prepared.receiptItem(),
                    prepared.billItem(),
                    prepared.allocation().getWarehouse(),
                    prepared.quantity(),
                    prepared.allocation().getUnitCostSnapshot());

            returnLineRepository.save(returnLine);
        }

        return toResponse(
                supplierReturn,
                returnLineRepository.findBySupplierReturnId(
                        supplierReturn.getId()));
    }

    @Transactional
    public SupplierReturnResponse approve(UUID returnId, String username) {

        UUID userId;
        try {
            userId = UUID.fromString(username);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ResourceConflictException("Authenticated user ID is invalid");
        }

        AppUser approver = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        if (!approver.isActive()) {
            throw new ResourceConflictException(
                    "Inactive users cannot approve supplier returns");
        }

        SupplierReturn initial = returnRepository.findById(returnId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier return not found: " + returnId));

        if (!"DRAFT".equals(initial.getStatus())) {
            throw new ResourceConflictException(
                    "Only draft supplier returns can be approved");
        }

        List<SupplierReturnLine> initialLines =
                returnLineRepository.findBySupplierReturnId(returnId);

        if (initialLines.isEmpty()) {
            throw new ResourceConflictException(
                    "Supplier return must contain at least one line");
        }

        List<UUID> receiptIds = initialLines.stream()
                .map(line -> line.getGoodsReceiptItem().getId())
                .distinct()
                .sorted()
                .toList();

        List<UUID> billIds = initialLines.stream()
                .map(SupplierReturnLine::getSupplierBillItem)
                .filter(java.util.Objects::nonNull)
                .map(item -> item.getSupplierBill().getId())
                .distinct()
                .sorted()
                .toList();

        Map<UUID, GoodsReceiptItem> receiptItems = new HashMap<>();

        for (UUID receiptId : receiptIds) {
            GoodsReceiptItem item = receiptItemRepository
                    .findByIdForUpdate(receiptId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Goods receipt item not found: " + receiptId));

            receiptItems.put(receiptId, item);
        }

        Map<UUID, com.hardwarestore.erp.payables.entity.SupplierBill>
                lockedBills = new HashMap<>();

        for (UUID billId : billIds) {
            var bill = billRepository.findByIdForUpdate(billId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Supplier bill not found: " + billId));

            lockedBills.put(billId, bill);
        }

        SupplierReturn supplierReturn = returnRepository
                .findByIdForUpdate(returnId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier return not found: " + returnId));

        if (!"DRAFT".equals(supplierReturn.getStatus())) {
            throw new ResourceConflictException(
                    "Supplier return is no longer a draft");
        }

        LocalDate returnDate = supplierReturn.getReturnDate();

        if (returnDate.isAfter(LocalDate.now())) {
            throw new ResourceConflictException(
                    "Supplier return date cannot be in the future");
        }

        List<SupplierReturnLine> lines =
                returnLineRepository.findBySupplierReturnId(returnId);

        Map<UUID, BigDecimal> requestedByReceipt = new HashMap<>();
        Map<UUID, BigDecimal> requestedUnbilled = new HashMap<>();
        Map<UUID, BigDecimal> requestedByBillItem = new HashMap<>();
        Map<String, BigDecimal> requestedByWarehouse = new HashMap<>();

        Map<UUID, List<GoodsReceiptItemWarehouseAllocation>> allocations =
                new HashMap<>();

        for (UUID receiptId : receiptIds) {
            GoodsReceiptItem receiptItem = receiptItems.get(receiptId);

            if (!supplierReturn.getSupplier().getId().equals(
                    receiptItem.getGoodsReceipt()
                            .getPurchaseOrder().getSupplier().getId())) {
                throw new ResourceConflictException(
                        "Goods receipt item belongs to a different supplier");
            }

            if (returnDate.isBefore(
                    receiptItem.getGoodsReceipt().getReceiptDate())) {
                throw new ResourceConflictException(
                        "Return date cannot be before goods receipt date");
            }

            allocations.put(receiptId,
                    allocationRepository
                            .findByGoodsReceiptItemIdOrderByWarehouseCodeAsc(
                                    receiptId));
        }

        for (SupplierReturnLine line : lines) {
            UUID receiptId = line.getGoodsReceiptItem().getId();
            UUID warehouseId = line.getWarehouse().getId();

            BigDecimal quantity = line.getQuantity();

            requestedByReceipt.merge(
                    receiptId, quantity, BigDecimal::add);

            String warehouseKey = receiptId + ":" + warehouseId;

            requestedByWarehouse.merge(
                    warehouseKey, quantity, BigDecimal::add);

            GoodsReceiptItemWarehouseAllocation allocation =
                    allocations.get(receiptId).stream()
                            .filter(candidate -> candidate.getWarehouse()
                                    .getId().equals(warehouseId))
                            .findFirst()
                            .orElseThrow(() -> new ResourceConflictException(
                                    "Return warehouse allocation no longer exists"));

            if (!allocation.getWarehouse().isActive()) {
                throw new ResourceConflictException(
                        "Return warehouse is inactive");
            }

            BigDecimal previousWarehouseReturns =
                    returnLineRepository
                            .sumApprovedQuantityByReceiptItemIdAndWarehouseId(
                                    receiptId, warehouseId);

            BigDecimal availableWarehouseQuantity =
                    allocation.getAllocatedQuantity()
                            .subtract(previousWarehouseReturns);

            if (requestedByWarehouse.get(warehouseKey)
                    .compareTo(availableWarehouseQuantity) > 0) {
                throw new ResourceConflictException(
                        "Return exceeds the remaining warehouse allocation");
            }

            SupplierBillItem billItem = line.getSupplierBillItem();

            if (billItem == null) {
                requestedUnbilled.merge(
                        receiptId, quantity, BigDecimal::add);
                continue;
            }

            var bill = lockedBills.get(billItem.getSupplierBill().getId());

            if (bill == null || !"ISSUED".equals(bill.getStatus())) {
                throw new ResourceConflictException(
                        "Only issued supplier bills can be returned as billed goods");
            }

            if (!billItem.getGoodsReceiptItem().getId().equals(receiptId)) {
                throw new ResourceConflictException(
                        "Supplier bill item does not match the goods receipt item");
            }

            if (!supplierReturn.getSupplier().getId()
                    .equals(bill.getSupplier().getId())) {
                throw new ResourceConflictException(
                        "Supplier bill belongs to a different supplier");
            }

            if (returnDate.isBefore(bill.getBillDate())) {
                throw new ResourceConflictException(
                        "Return date cannot be before the supplier bill date");
            }

            requestedByBillItem.merge(
                    billItem.getId(), quantity, BigDecimal::add);
        }

        for (UUID receiptId : receiptIds) {
            GoodsReceiptItem receiptItem = receiptItems.get(receiptId);

            BigDecimal previouslyReturned =
                    returnLineRepository.sumApprovedQuantityByReceiptItemId(
                            receiptId);

            BigDecimal available =
                    receiptItem.getReceivedQuantity()
                            .subtract(previouslyReturned);

            if (requestedByReceipt.getOrDefault(
                    receiptId, BigDecimal.ZERO).compareTo(available) > 0) {
                throw new ResourceConflictException(
                        "Combined billed and unbilled returns exceed received quantity");
            }

            BigDecimal billed =
                    billItemRepository.sumNonVoidedBilledQuantity(receiptId);

            BigDecimal previousUnbilled =
                    returnLineRepository
                            .sumApprovedUnbilledQuantityByReceiptItemId(receiptId);

            BigDecimal unbilledAvailable =
                    receiptItem.getReceivedQuantity()
                            .subtract(billed)
                            .subtract(previousUnbilled);

            if (requestedUnbilled.getOrDefault(
                            receiptId, BigDecimal.ZERO)
                    .compareTo(unbilledAvailable) > 0) {
                throw new ResourceConflictException(
                        "Unbilled return exceeds remaining unbilled quantity");
            }
        }

        for (SupplierReturnLine line : lines) {
            SupplierBillItem billItem = line.getSupplierBillItem();

            if (billItem == null) {
                continue;
            }

            BigDecimal previous =
                    returnLineRepository
                            .sumApprovedQuantityBySupplierBillItemId(
                                    billItem.getId());

            if (requestedByBillItem.get(billItem.getId())
                    .add(previous)
                    .compareTo(billItem.getBilledQuantity()) > 0) {
                throw new ResourceConflictException(
                        "Billed return exceeds the remaining billed quantity");
            }
        }

        Map<String, BigDecimal> groupedQuantities = new LinkedHashMap<>();

        Map<String, UUID[]> groupedIds = new LinkedHashMap<>();

        for (SupplierReturnLine line : lines) {
            UUID productId = line.getProduct().getId();
            UUID warehouseId = line.getWarehouse().getId();
            String key = productId + ":" + warehouseId;

            groupedQuantities.merge(
                    key, line.getQuantity(), BigDecimal::add);

            groupedIds.put(key, new UUID[]{productId, warehouseId});
        }

        List<SupplierReturnAllocation> inventoryAllocations =
                groupedQuantities.entrySet().stream()
                        .map(entry -> {
                            UUID[] ids = groupedIds.get(entry.getKey());
                            return new SupplierReturnAllocation(
                                    ids[0], ids[1], entry.getValue());
                        })
                        .toList();

        List<SupplierReturnCost> costs =
                inventoryService.dispatchSupplierReturnAllocations(
                        inventoryAllocations,
                        returnId,
                        supplierReturn.getNotes(),
                        username);

        Map<String, SupplierReturnCost> costsByKey = new HashMap<>();

        for (SupplierReturnCost cost : costs) {
            String key = cost.productId() + ":" + cost.warehouseId();
            costsByKey.put(key, cost);
        }

        Map<SupplierReturnLine, BigDecimal> inventoryValues =
                new LinkedHashMap<>();

        for (var group : groupedQuantities.entrySet()) {
            SupplierReturnCost cost = costsByKey.get(group.getKey());

            if (cost == null
                    || cost.quantity() == null
                    || cost.unitCost() == null
                    || cost.lineCost() == null
                    || cost.quantity().compareTo(group.getValue()) != 0
                    || cost.unitCost().signum() < 0
                    || cost.lineCost().signum() < 0) {
                throw new ResourceConflictException(
                        "Inventory service returned an invalid cost for an allocation");
            }

            List<SupplierReturnLine> groupLines = lines.stream()
                    .filter(line -> (line.getProduct().getId()
                            + ":" + line.getWarehouse().getId())
                            .equals(group.getKey()))
                    .toList();

            BigDecimal groupValue =
                    cost.lineCost().setScale(2, RoundingMode.HALF_UP);

            BigDecimal allocatedValue = BigDecimal.ZERO.setScale(2);

            for (int i = 0; i < groupLines.size(); i++) {
                SupplierReturnLine line = groupLines.get(i);

                BigDecimal value;

                if (i == groupLines.size() - 1) {
                    value = groupValue.subtract(allocatedValue);
                } else {
                    value = groupValue.multiply(line.getQuantity())
                            .divide(group.getValue(), 2, RoundingMode.HALF_UP);

                    allocatedValue = allocatedValue.add(value);
                }

                inventoryValues.put(line, value);
            }
        }

        BigDecimal grniTotal = BigDecimal.ZERO;
        BigDecimal inventoryTotal = BigDecimal.ZERO;
        BigDecimal taxableTotal = BigDecimal.ZERO;
        BigDecimal cgstTotal = BigDecimal.ZERO;
        BigDecimal sgstTotal = BigDecimal.ZERO;
        BigDecimal igstTotal = BigDecimal.ZERO;
        BigDecimal creditTotal = BigDecimal.ZERO;

        for (SupplierReturnLine line : lines) {
            BigDecimal inventoryValue = inventoryValues.get(line);

            inventoryTotal = inventoryTotal.add(inventoryValue);

            SupplierBillItem billItem = line.getSupplierBillItem();

            if (billItem == null) {
                BigDecimal grni = line.getQuantity()
                        .multiply(line.getBaselineUnitCost())
                        .setScale(2, RoundingMode.HALF_UP);

                line.setUnbilledAmounts(grni, inventoryValue);
                grniTotal = grniTotal.add(grni);
                continue;
            }

            var bill = lockedBills.get(billItem.getSupplierBill().getId());

            BigDecimal unitCost = billItem.getUnitCost();
            BigDecimal gstRate = billItem.getGstRate();

            BigDecimal taxable = line.getQuantity()
                    .multiply(unitCost)
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal tax = taxable.multiply(gstRate)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);

            BigDecimal cgst = BigDecimal.ZERO.setScale(2);
            BigDecimal sgst = BigDecimal.ZERO.setScale(2);
            BigDecimal igst = BigDecimal.ZERO.setScale(2);

            if (bill.getGstTreatment() == null) {
                throw new ResourceConflictException(
                        "Supplier bill has no valid GST treatment");
            }

            switch (bill.getGstTreatment()) {
                case NOT_APPLICABLE -> {
                    if (tax.signum() != 0) {
                        throw new ResourceConflictException(
                                "Non-taxable supplier bill has a non-zero GST calculation");
                    }
                }
                case INTRA_STATE -> {
                    cgst = tax.divide(new BigDecimal("2"), 2, RoundingMode.HALF_UP);
                    sgst = tax.subtract(cgst);
                }
                case INTER_STATE -> igst = tax;
                default -> throw new ResourceConflictException(
                        "Supplier bill has no valid GST treatment");
            }

            BigDecimal supplierCredit = taxable.add(tax);

            line.setBilledAmounts(
                    unitCost, gstRate, taxable,
                    cgst, sgst, igst,
                    supplierCredit, inventoryValue);

            taxableTotal = taxableTotal.add(taxable);
            cgstTotal = cgstTotal.add(cgst);
            sgstTotal = sgstTotal.add(sgst);
            igstTotal = igstTotal.add(igst);
            creditTotal = creditTotal.add(supplierCredit);
        }

        supplierReturn.updateTotals(
                grniTotal.setScale(2, RoundingMode.HALF_UP),
                inventoryTotal.setScale(2, RoundingMode.HALF_UP),
                taxableTotal.setScale(2, RoundingMode.HALF_UP),
                cgstTotal.setScale(2, RoundingMode.HALF_UP),
                sgstTotal.setScale(2, RoundingMode.HALF_UP),
                igstTotal.setScale(2, RoundingMode.HALF_UP),
                creditTotal.setScale(2, RoundingMode.HALF_UP));

        supplierReturn.approve(approver);
        returnRepository.saveAndFlush(supplierReturn);
        returnLineRepository.saveAllAndFlush(lines);

        if (creditTotal.signum() > 0) {
            var number = numberService.nextSupplierCredit(returnDate);

            SupplierCredit credit = SupplierCredit.issue(
                    number.documentNumber(),
                    number.financialYear(),
                    supplierReturn,
                    returnDate,
                    null,
                    approver);

            creditRepository.saveAndFlush(credit);
        }

        accountingService.postSupplierReturn(
                supplierReturn, lines, approver.getId());

        return toResponse(supplierReturn, lines);
    }

    private SupplierReturnResponse toResponse(
            SupplierReturn supplierReturn,
            List<SupplierReturnLine> lines) {

        List<SupplierReturnLineResponse> lineResponses =
                lines.stream()
                        .map(line -> new SupplierReturnLineResponse(
                                line.getId(),
                                line.getGoodsReceiptItem().getId(),
                                line.getSupplierBillItem() == null
                                        ? null
                                        : line.getSupplierBillItem().getId(),
                                line.getProduct().getId(),
                                line.getProductNameSnapshot(),
                                line.getSkuSnapshot(),
                                line.getWarehouse().getId(),
                                line.getWarehouse().getCode(),
                                line.getQuantity(),
                                line.getBaselineUnitCost(),
                                line.getSupplierCreditAmount(),
                                line.getInventoryValue()))
                        .toList();

        return new SupplierReturnResponse(
                supplierReturn.getId(),
                supplierReturn.getReturnNumber(),
                supplierReturn.getFinancialYear(),
                supplierReturn.getSupplier().getId(),
                supplierReturn.getSupplier().getName(),
                supplierReturn.getStatus(),
                supplierReturn.getReturnDate(),
                supplierReturn.getReason(),
                supplierReturn.getNotes(),
                supplierReturn.getCreditTotal(),
                supplierReturn.getCreatedAt(),
                lineResponses);
    }

    private record PreparedLine(
            GoodsReceiptItem receiptItem,
            SupplierBillItem billItem,
            GoodsReceiptItemWarehouseAllocation allocation,
            BigDecimal quantity) {}
}
