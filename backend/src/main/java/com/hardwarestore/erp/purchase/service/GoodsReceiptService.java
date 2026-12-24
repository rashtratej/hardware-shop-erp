package com.hardwarestore.erp.purchase.service;

import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.inventory.dto.PurchaseGoodsAllocation;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.purchase.dto.*;
import com.hardwarestore.erp.purchase.entity.*;
import com.hardwarestore.erp.purchase.repository.*;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class GoodsReceiptService {

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderItemRepository purchaseOrderItemRepository;
    private final GoodsReceiptRepository goodsReceiptRepository;
    private final GoodsReceiptItemRepository goodsReceiptItemRepository;
    private final GoodsReceiptItemWarehouseAllocationRepository allocationRepository;
    private final WarehouseRepository warehouseRepository;
    private final InventoryService inventoryService;
    private final AppUserRepository appUserRepository;
    private final GoodsReceiptAccountingService goodsReceiptAccountingService;

    public GoodsReceiptService(
            PurchaseOrderRepository purchaseOrderRepository,
            PurchaseOrderItemRepository purchaseOrderItemRepository,
            GoodsReceiptRepository goodsReceiptRepository,
            GoodsReceiptItemRepository goodsReceiptItemRepository,
            GoodsReceiptItemWarehouseAllocationRepository allocationRepository,
            WarehouseRepository warehouseRepository,
            InventoryService inventoryService,
            AppUserRepository appUserRepository,
            GoodsReceiptAccountingService goodsReceiptAccountingService
    ) {
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.purchaseOrderItemRepository = purchaseOrderItemRepository;
        this.goodsReceiptRepository = goodsReceiptRepository;
        this.goodsReceiptItemRepository = goodsReceiptItemRepository;
        this.allocationRepository = allocationRepository;
        this.warehouseRepository = warehouseRepository;
        this.inventoryService = inventoryService;
        this.appUserRepository = appUserRepository;
        this.goodsReceiptAccountingService = goodsReceiptAccountingService;
    }

    @Transactional
    public GoodsReceiptResponse create(
            UUID purchaseOrderId,
            GoodsReceiptRequest request,
            String userId
    ) {
        UUID authenticatedUserId = getAuthenticatedUserId(userId);

        // Serialize receipts against the same purchase order.
        PurchaseOrder order = purchaseOrderRepository
                .findByIdForUpdate(purchaseOrderId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Purchase order not found: " + purchaseOrderId
                ));

        if (order.getStatus() != PurchaseOrderStatus.APPROVED
                && order.getStatus() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new ResourceConflictException(
                    "Goods can only be received against approved or partially received purchase orders. "
                            + "Check the purchase order status before retrying."
            );
        }

        List<PurchaseOrderItem> orderItems =
                purchaseOrderItemRepository.findByPurchaseOrderId(order.getId());

        if (orderItems.isEmpty()) {
            throw new ResourceConflictException(
                    "This purchase order has no items to receive."
            );
        }

        Map<UUID, PurchaseOrderItem> itemMap = new HashMap<>();
        for (PurchaseOrderItem item : orderItems) {
            itemMap.put(item.getId(), item);
        }

        Set<UUID> requestedItemIds = new HashSet<>();
        List<PreparedReceiptItem> preparedItems = new ArrayList<>();

        for (GoodsReceiptItemRequest itemRequest : request.items()) {
            UUID orderItemId = itemRequest.purchaseOrderItemId();

            if (!requestedItemIds.add(orderItemId)) {
                throw new ResourceConflictException(
                        "The same purchase-order item appears more than once. "
                                + "Combine its received quantity into one receipt line."
                );
            }

            PurchaseOrderItem orderItem = itemMap.get(orderItemId);

            if (orderItem == null) {
                throw new ResourceConflictException(
                        "A receipt item does not belong to this purchase order. "
                                + "Select an item from the selected purchase order."
                );
            }

            BigDecimal receivedQuantity = itemRequest.receivedQuantity();

            if (receivedQuantity == null || receivedQuantity.signum() <= 0) {
                throw new ResourceConflictException(
                        "Received quantity must be greater than zero."
                );
            }

            validateQuantityPrecision(
                    receivedQuantity,
                    orderItem,
                    "Received quantity"
            );

            BigDecimal outstanding = orderItem.getOutstandingQuantity();
            if (receivedQuantity.compareTo(outstanding) > 0) {
                throw new ResourceConflictException(
                        "Received quantity " + receivedQuantity
                                + " exceeds the outstanding purchase-order quantity "
                                + outstanding + " for " + orderItem.getSkuSnapshot()
                                + ". Check previous receipts and the delivery quantity."
                );
            }

            List<PreparedWarehouseAllocation> allocations =
                    prepareAllocations(itemRequest, orderItem, receivedQuantity);

            preparedItems.add(new PreparedReceiptItem(
                    orderItem,
                    receivedQuantity,
                    allocations
            ));
        }

        // Stable ordering before the inventory service acquires product locks.
        preparedItems.sort(
                Comparator.comparing(
                        item -> item.orderItem().getProduct().getId()
                )
        );

        GoodsReceipt receipt = GoodsReceipt.create(
                order,
                request.receiptDate(),
                normalize(request.supplierDeliveryNote()),
                normalize(request.notes()),
                authenticatedUserId
        );

        GoodsReceipt savedReceipt =
                goodsReceiptRepository.saveAndFlush(receipt);

        List<GoodsReceiptItem> receiptItems = new ArrayList<>();
        List<GoodsReceiptItemWarehouseAllocation> allocationEntities =
                new ArrayList<>();
        List<PurchaseGoodsAllocation> inventoryAllocations =
                new ArrayList<>();

        for (PreparedReceiptItem prepared : preparedItems) {
            PurchaseOrderItem orderItem = prepared.orderItem();

            orderItem.recordReceivedQuantity(prepared.quantity());

            GoodsReceiptItem receiptItem = GoodsReceiptItem.create(
                    savedReceipt,
                    orderItem,
                    prepared.quantity()
            );

            receiptItems.add(receiptItem);
        }

        goodsReceiptItemRepository.saveAllAndFlush(receiptItems);

        // Persist the warehouse split and prepare one atomic inventory batch.
        for (int i = 0; i < preparedItems.size(); i++) {
            PreparedReceiptItem prepared = preparedItems.get(i);
            GoodsReceiptItem receiptItem = receiptItems.get(i);

            for (PreparedWarehouseAllocation preparedAllocation
                    : prepared.allocations()) {

                Warehouse warehouse = preparedAllocation.warehouse();
                BigDecimal quantity = preparedAllocation.quantity();
                BigDecimal unitCost = prepared.orderItem().getUnitCost();

                allocationEntities.add(
                        GoodsReceiptItemWarehouseAllocation.create(
                                receiptItem,
                                warehouse,
                                quantity,
                                unitCost
                        )
                );

                inventoryAllocations.add(new PurchaseGoodsAllocation(
                        prepared.orderItem().getProduct().getId(),
                        warehouse.getId(),
                        quantity,
                        unitCost
                ));
            }
        }

        allocationRepository.saveAllAndFlush(allocationEntities);

        String movementNotes = "Goods receipt " +
                savedReceipt.getReceiptNumber();

        // One call handles all products and warehouses. Any failure rolls
        // back receipt rows, allocation rows, PO quantities and inventory.
        inventoryService.receivePurchaseGoodsAllocations(
                inventoryAllocations,
                savedReceipt.getId(),
                movementNotes,
                userId
        );

        // Inventory and accounting must succeed or roll back together.
        goodsReceiptAccountingService.postGoodsReceipt(
                savedReceipt,
                receiptItems);

        boolean fullyReceived = orderItems.stream()
                .allMatch(item ->
                        item.getOutstandingQuantity()
                                .compareTo(BigDecimal.ZERO) == 0
                );

        if (fullyReceived) {
            order.markReceived();
        } else {
            order.markPartiallyReceived();
        }

        purchaseOrderRepository.flush();

        return toResponse(savedReceipt, receiptItems);
    }

    private List<PreparedWarehouseAllocation> prepareAllocations(
            GoodsReceiptItemRequest itemRequest,
            PurchaseOrderItem orderItem,
            BigDecimal receivedQuantity
    ) {
        List<GoodsReceiptWarehouseAllocationRequest> requestedAllocations =
                itemRequest.allocations();

        // Backward compatibility: older clients without an allocations
        // property continue to receive goods into the MAIN warehouse.
        if (requestedAllocations == null) {
            Warehouse main = warehouseRepository
                    .findByCodeAndActiveTrue("MAIN")
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Active MAIN warehouse not found. Activate or restore MAIN "
                                    + "before receiving goods without explicit allocations."
                    ));

            return List.of(new PreparedWarehouseAllocation(
                    main,
                    receivedQuantity
            ));
        }

        if (requestedAllocations.isEmpty()) {
            throw new ResourceConflictException(
                    "Warehouse allocations were supplied but the list is empty. "
                            + "Add at least one warehouse allocation or omit allocations to use MAIN."
            );
        }

        Set<UUID> warehouseIds = new HashSet<>();
        List<PreparedWarehouseAllocation> prepared = new ArrayList<>();
        BigDecimal allocatedTotal = BigDecimal.ZERO;

        for (GoodsReceiptWarehouseAllocationRequest allocation
                : requestedAllocations) {

            if (allocation == null
                    || allocation.warehouseId() == null
                    || allocation.quantity() == null) {
                throw new ResourceConflictException(
                        "Each warehouse allocation must contain a warehouse and quantity."
                );
            }

            if (!warehouseIds.add(allocation.warehouseId())) {
                throw new ResourceConflictException(
                        "A warehouse is listed more than once for "
                                + orderItem.getSkuSnapshot()
                                + ". Combine quantities for the same warehouse."
                );
            }

            if (allocation.quantity().signum() <= 0) {
                throw new ResourceConflictException(
                        "Warehouse allocation quantity must be greater than zero for "
                                + orderItem.getSkuSnapshot() + "."
                );
            }

            validateQuantityPrecision(
                    allocation.quantity(),
                    orderItem,
                    "Warehouse allocation quantity"
            );

            Warehouse warehouse = warehouseRepository
                    .findById(allocation.warehouseId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Warehouse not found: " + allocation.warehouseId()
                    ));

            prepared.add(new PreparedWarehouseAllocation(
                    warehouse,
                    allocation.quantity()
            ));

            allocatedTotal = allocatedTotal.add(allocation.quantity());
        }

        if (allocatedTotal.compareTo(receivedQuantity) != 0) {
            throw new ResourceConflictException(
                    "Warehouse allocations total " + allocatedTotal
                            + " but received quantity is " + receivedQuantity
                            + " for " + orderItem.getSkuSnapshot()
                            + ". Adjust the allocation quantities so they exactly equal the received quantity."
            );
        }

        prepared.sort(
                Comparator.comparing(
                        allocation -> allocation.warehouse().getId()
                )
        );

        return prepared;
    }

    private void validateQuantityPrecision(
            BigDecimal quantity,
            PurchaseOrderItem orderItem,
            String fieldName
    ) {
        try {
            quantity.setScale(
                    orderItem.getProduct().getUom().getQuantityScale(),
                    RoundingMode.UNNECESSARY
            );
        } catch (ArithmeticException exception) {
            throw new ResourceConflictException(
                    fieldName + " for " + orderItem.getSkuSnapshot()
                            + " exceeds the precision allowed for "
                            + orderItem.getUomCodeSnapshot() + "."
            );
        }
    }

    @Transactional(readOnly = true)
    public List<GoodsReceiptResponse> getByPurchaseOrder(
            UUID purchaseOrderId
    ) {
        if (!purchaseOrderRepository.existsById(purchaseOrderId)) {
            throw new ResourceNotFoundException(
                    "Purchase order not found: " + purchaseOrderId
            );
        }

        return goodsReceiptRepository
                .findByPurchaseOrderIdOrderByReceiptDateDesc(purchaseOrderId)
                .stream()
                .map(receipt -> toResponse(
                        receipt,
                        goodsReceiptItemRepository.findByGoodsReceiptId(
                                receipt.getId()
                        )
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public GoodsReceiptResponse getById(UUID receiptId) {
        GoodsReceipt receipt = goodsReceiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Goods receipt not found: " + receiptId
                ));

        return toResponse(
                receipt,
                goodsReceiptItemRepository.findByGoodsReceiptId(receiptId)
        );
    }

    private UUID getAuthenticatedUserId(String userId) {
        UUID id;

        try {
            id = UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            throw new ResourceNotFoundException(
                    "Authenticated user not found"
            );
        }

        return appUserRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"
                ))
                .getId();
    }

    private GoodsReceiptResponse toResponse(
            GoodsReceipt receipt,
            List<GoodsReceiptItem> items
    ) {
        List<UUID> itemIds = items.stream()
                .map(GoodsReceiptItem::getId)
                .toList();

        Map<UUID, List<GoodsReceiptWarehouseAllocationResponse>> allocationsByItem =
                new HashMap<>();

        if (!itemIds.isEmpty()) {
            allocationRepository
                    .findByGoodsReceiptItemIdInOrderByGoodsReceiptItemIdAscWarehouseCodeAsc(
                            itemIds
                    )
                    .forEach(allocation -> {
                        Warehouse warehouse = allocation.getWarehouse();

                        allocationsByItem
                                .computeIfAbsent(
                                        allocation.getGoodsReceiptItem().getId(),
                                        ignored -> new ArrayList<>()
                                )
                                .add(new GoodsReceiptWarehouseAllocationResponse(
                                        allocation.getId(),
                                        warehouse.getId(),
                                        warehouse.getCode(),
                                        warehouse.getName(),
                                        allocation.getAllocatedQuantity(),
                                        allocation.getUnitCostSnapshot()
                                ));
                    });
        }

        List<GoodsReceiptItemResponse> itemResponses = items.stream()
                .map(item -> {
                    PurchaseOrderItem orderItem =
                            item.getPurchaseOrderItem();

                    return new GoodsReceiptItemResponse(
                            item.getId(),
                            orderItem.getId(),
                            item.getProduct().getId(),
                            orderItem.getSkuSnapshot(),
                            orderItem.getProductNameSnapshot(),
                            orderItem.getUomCodeSnapshot(),
                            item.getReceivedQuantity(),
                            allocationsByItem.getOrDefault(
                                    item.getId(),
                                    List.of()
                            )
                    );
                })
                .toList();

        return new GoodsReceiptResponse(
                receipt.getId(),
                receipt.getReceiptNumber(),
                receipt.getPurchaseOrder().getId(),
                receipt.getPurchaseOrder().getPoNumber(),
                receipt.getReceiptDate(),
                receipt.getSupplierDeliveryNote(),
                receipt.getNotes(),
                receipt.getReceivedBy(),
                receipt.getCreatedAt(),
                itemResponses
        );
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private record PreparedReceiptItem(
            PurchaseOrderItem orderItem,
            BigDecimal quantity,
            List<PreparedWarehouseAllocation> allocations
    ) {}

    private record PreparedWarehouseAllocation(
            Warehouse warehouse,
            BigDecimal quantity
    ) {}
}
