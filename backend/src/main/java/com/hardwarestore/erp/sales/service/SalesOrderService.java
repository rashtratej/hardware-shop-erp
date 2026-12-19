package com.hardwarestore.erp.sales.service;

import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.GstRate;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.repository.ProductRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.customer.repository.CustomerRepository;
import com.hardwarestore.erp.inventory.dto.SalesDispatchAllocation;
import com.hardwarestore.erp.inventory.dto.SalesDispatchCost;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.sales.entity.SalesOrderItemDispatchAllocation;
import com.hardwarestore.erp.sales.repository.SalesOrderItemDispatchAllocationRepository;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import com.hardwarestore.erp.sales.dto.*;
import com.hardwarestore.erp.sales.entity.SalesOrder;
import com.hardwarestore.erp.sales.entity.SalesOrderItem;
import com.hardwarestore.erp.sales.entity.SalesOrderStatus;
import com.hardwarestore.erp.sales.repository.SalesOrderItemRepository;
import com.hardwarestore.erp.sales.repository.SalesOrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

@Service
public class SalesOrderService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final SalesOrderRepository orderRepository;
    private final SalesOrderItemRepository itemRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final AppUserRepository appUserRepository;
    private final InventoryService inventoryService;
    private final WarehouseRepository warehouseRepository;
    private final SalesOrderItemDispatchAllocationRepository dispatchAllocationRepository;

    public SalesOrderService(
            SalesOrderRepository orderRepository,
            SalesOrderItemRepository itemRepository,
            CustomerRepository customerRepository,
            ProductRepository productRepository,
            AppUserRepository appUserRepository,
            InventoryService inventoryService,
            WarehouseRepository warehouseRepository,
            SalesOrderItemDispatchAllocationRepository dispatchAllocationRepository
    ) {
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.appUserRepository = appUserRepository;
        this.inventoryService = inventoryService;
        this.warehouseRepository = warehouseRepository;
        this.dispatchAllocationRepository = dispatchAllocationRepository;
    }

    @Transactional
    public SalesOrderResponse create(
            SalesOrderRequest request,
            String userId
    ) {
        UUID createdBy = requireUser(userId);
        Customer customer = requireActiveCustomer(request.customerId());

        String orderNumber = "SO-" + YearMonth.now()
                + "-" + UUID.randomUUID().toString()
                .substring(0, 8).toUpperCase(Locale.ROOT);

        SalesOrder order = orderRepository.save(
                SalesOrder.create(
                        orderNumber,
                        customer,
                        request.orderDate(),
                        normalize(request.notes()),
                        createdBy
                )
        );

        replaceItems(order, request.items());

        return toResponse(order);
    }

    @Transactional
    public SalesOrderResponse updateDraft(
            UUID orderId,
            SalesOrderRequest request
    ) {
        SalesOrder order = requireOrderForUpdate(orderId);
        Customer customer = requireActiveCustomer(request.customerId());

        try {
            order.updateDraft(
                    customer,
                    request.orderDate(),
                    normalize(request.notes())
            );
        } catch (IllegalStateException exception) {
            throw new ResourceConflictException(exception.getMessage());
        }

        List<UUID> oldItemIds = itemRepository
                .findBySalesOrderIdOrderByLineNumber(orderId)
                .stream()
                .map(SalesOrderItem::getId)
                .toList();

        if (!oldItemIds.isEmpty()) {
            dispatchAllocationRepository.deleteBySalesOrderItemIdIn(oldItemIds);
            dispatchAllocationRepository.flush();
        }

        itemRepository.deleteBySalesOrderId(orderId);
        itemRepository.flush();

        replaceItems(order, request.items());

        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public SalesOrderResponse getById(UUID id) {
        SalesOrder order = orderRepository.findDetailedById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Sales order not found")
                );
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public Page<SalesOrderResponse> search(
            SalesOrderStatus status,
            UUID customerId,
            Pageable pageable
    ) {
        return orderRepository.search(status, customerId, pageable)
                .map(this::toResponse);
    }

    @Transactional
    public SalesOrderResponse confirm(UUID orderId, String userId) {
        requireUser(userId);

        SalesOrder order = requireOrderForUpdate(orderId);
        List<SalesOrderItem> items =
                itemRepository.findBySalesOrderIdOrderByLineNumber(orderId);

        if (items.isEmpty()) {
            throw new ResourceConflictException(
                    "Cannot confirm a sales order without items"
            );
        }

        List<UUID> itemIds = items.stream()
                .map(SalesOrderItem::getId)
                .toList();

        List<SalesOrderItemDispatchAllocation> allocations =
                dispatchAllocationRepository
                        .findBySalesOrderItemIdInOrderBySalesOrderItemIdAscWarehouseCodeAsc(
                                itemIds
                        );

        if (allocations.isEmpty()) {
            throw new ResourceConflictException(
                    "Sales order has no warehouse allocations. Update the draft and allocate its items."
            );
        }

        List<SalesDispatchAllocation> dispatchRequests = allocations.stream()
                .map(allocation -> new SalesDispatchAllocation(
                        allocation.getSalesOrderItem().getProduct().getId(),
                        allocation.getWarehouse().getId(),
                        allocation.getDispatchedQuantity()
                ))
                .toList();

        List<SalesDispatchCost> dispatchCosts =
                inventoryService.dispatchSalesOrderAllocations(
                        dispatchRequests,
                        order.getId(),
                        "Sales order " + order.getOrderNumber(),
                        userId
                );

        Map<String, SalesDispatchCost> costByProductWarehouse =
                new HashMap<>();

        for (SalesDispatchCost cost : dispatchCosts) {
            costByProductWarehouse.put(
                    costKey(cost.productId(), cost.warehouseId()),
                    cost
            );
        }

        Map<UUID, BigDecimal> totalCostByItem = new HashMap<>();

        for (SalesOrderItemDispatchAllocation allocation : allocations) {
            UUID itemId = allocation.getSalesOrderItem().getId();
            UUID productId = allocation.getSalesOrderItem().getProduct().getId();
            UUID warehouseId = allocation.getWarehouse().getId();

            SalesDispatchCost cost = costByProductWarehouse.get(
                    costKey(productId, warehouseId)
            );

            if (cost == null) {
                throw new IllegalStateException(
                        "Dispatch cost result is missing for product "
                                + productId + " and warehouse " + warehouseId
                );
            }

            allocation.captureCost(cost.unitCost());

            totalCostByItem.merge(
                    itemId,
                    allocation.getLineCostSnapshot(),
                    BigDecimal::add
            );
        }

        for (SalesOrderItem item : items) {
            BigDecimal totalCost = totalCostByItem.get(item.getId());

            if (totalCost == null) {
                throw new ResourceConflictException(
                        "No dispatch cost was captured for sales order line "
                                + item.getLineNumber()
                );
            }

            BigDecimal aggregateUnitCost = totalCost.divide(
                    item.getQuantity(),
                    4,
                    RoundingMode.HALF_UP
            );

            item.captureUnitCost(aggregateUnitCost);
        }

        dispatchAllocationRepository.saveAllAndFlush(allocations);
        itemRepository.flush();

        try {
            order.confirm();
        } catch (IllegalStateException exception) {
            throw new ResourceConflictException(exception.getMessage());
        }

        orderRepository.flush();
        return toResponse(order);
    }

    @Transactional
    public SalesOrderResponse cancel(
            UUID orderId,
            String reason
    ) {
        SalesOrder order = requireOrderForUpdate(orderId);

        try {
            order.cancel(reason.trim());
        } catch (IllegalStateException exception) {
            throw new ResourceConflictException(exception.getMessage());
        }

        return toResponse(order);
    }

    private void replaceItems(
            SalesOrder order,
            List<SalesOrderItemRequest> requests
    ) {
        Set<UUID> productIds = new HashSet<>();
        List<SalesOrderItem> items = new ArrayList<>();
        Map<UUID, List<SalesOrderWarehouseAllocationRequest>> allocationsByProduct =
                new HashMap<>();

        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);
        BigDecimal taxTotal = BigDecimal.ZERO.setScale(2);

        int lineNumber = 1;

        for (SalesOrderItemRequest request : requests) {
            if (!productIds.add(request.productId())) {
                throw new ResourceConflictException(
                        "Duplicate product in sales order: "
                                + request.productId()
                );
            }

            Product product = productRepository
                    .findByIdAndActiveTrue(request.productId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Active product not found: "
                                            + request.productId()
                            )
                    );

            BigDecimal quantity = normalizeQuantity(
                    request.quantity(),
                    product
            );

            BigDecimal unitPrice = request.unitSalePrice() == null
                    ? product.getDefaultSalePrice()
                    : request.unitSalePrice();

            unitPrice = unitPrice.setScale(2, RoundingMode.UNNECESSARY);

            GstRate gst = product.getGstRate();
            validateGst(gst, order.getOrderDate());

            BigDecimal taxableValue = quantity
                    .multiply(unitPrice)
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal taxAmount = taxableValue
                    .multiply(gst.getGstRate())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);

            BigDecimal lineTotal = taxableValue.add(taxAmount);

            List<SalesOrderWarehouseAllocationRequest> requestedAllocations =
                    request.allocations();

            if (requestedAllocations == null) {
                Warehouse main = warehouseRepository
                        .findByCodeAndActiveTrue("MAIN")
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Active MAIN warehouse not found"
                        ));

                requestedAllocations = List.of(
                        new SalesOrderWarehouseAllocationRequest(
                                main.getId(),
                                quantity
                        )
                );
            }

            if (requestedAllocations.isEmpty()) {
                throw new ResourceConflictException(
                        "Sales order line " + lineNumber
                                + " must have at least one warehouse allocation"
                );
            }

            Set<UUID> warehouseIds = new HashSet<>();
            BigDecimal allocatedTotal = BigDecimal.ZERO;

            for (SalesOrderWarehouseAllocationRequest allocation : requestedAllocations) {
                if (allocation == null
                        || allocation.warehouseId() == null
                        || allocation.quantity() == null) {
                    throw new ResourceConflictException(
                            "Every warehouse allocation must specify a warehouse and quantity"
                    );
                }

                if (!warehouseIds.add(allocation.warehouseId())) {
                    throw new ResourceConflictException(
                            "Duplicate warehouse allocation on sales order line "
                                    + lineNumber
                    );
                }

                Warehouse warehouse = warehouseRepository
                        .findById(allocation.warehouseId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Warehouse not found: " + allocation.warehouseId()
                        ));

                if (!warehouse.isActive()) {
                    throw new ResourceConflictException(
                            "Warehouse " + warehouse.getCode()
                                    + " is inactive. Activate it before allocating sales."
                    );
                }

                BigDecimal allocatedQuantity = normalizeQuantity(
                        allocation.quantity(),
                        product
                );

                if (allocatedQuantity.signum() <= 0) {
                    throw new ResourceConflictException(
                            "Allocation quantity must be greater than zero for "
                                    + product.getSku()
                    );
                }

                allocatedTotal = allocatedTotal.add(allocatedQuantity);
            }

            if (allocatedTotal.compareTo(quantity) != 0) {
                throw new ResourceConflictException(
                        "Warehouse allocations for " + product.getSku()
                                + " total " + allocatedTotal.toPlainString()
                                + " but the sales order line quantity is "
                                + quantity.toPlainString()
                                + ". Adjust the allocations so they equal the line quantity."
                );
            }

            items.add(SalesOrderItem.create(
                    order,
                    product,
                    lineNumber++,
                    quantity,
                    unitPrice,
                    gst.getGstRate(),
                    taxableValue,
                    taxAmount,
                    lineTotal
            ));

            allocationsByProduct.put(product.getId(), requestedAllocations);

            subtotal = subtotal.add(taxableValue);
            taxTotal = taxTotal.add(taxAmount);
        }

        itemRepository.saveAllAndFlush(items);

        List<SalesOrderItemDispatchAllocation> allocationEntities =
                new ArrayList<>();

        for (SalesOrderItem item : items) {
            List<SalesOrderWarehouseAllocationRequest> requested =
                    allocationsByProduct.get(item.getProduct().getId());

            for (SalesOrderWarehouseAllocationRequest allocation : requested) {
                Warehouse warehouse = warehouseRepository
                        .findById(allocation.warehouseId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Warehouse not found: " + allocation.warehouseId()
                        ));

                allocationEntities.add(
                        SalesOrderItemDispatchAllocation.create(
                                item,
                                warehouse,
                                normalizeQuantity(
                                        allocation.quantity(),
                                        item.getProduct()
                                )
                        )
                );
            }
        }

        dispatchAllocationRepository.saveAllAndFlush(allocationEntities);

        order.updateTotals(
                subtotal.setScale(2, RoundingMode.HALF_UP),
                taxTotal.setScale(2, RoundingMode.HALF_UP),
                subtotal.add(taxTotal).setScale(2, RoundingMode.HALF_UP)
        );

        orderRepository.flush();
        itemRepository.flush();
        dispatchAllocationRepository.flush();
    }

    private BigDecimal normalizeQuantity(
            BigDecimal quantity,
            Product product
    ) {
        try {
            return quantity.setScale(
                    product.getUom().getQuantityScale(),
                    RoundingMode.UNNECESSARY
            );
        } catch (ArithmeticException exception) {
            throw new ResourceConflictException(
                    "Quantity exceeds the precision allowed for "
                            + product.getUom().getCode()
            );
        }
    }

    private void validateGst(GstRate gst, LocalDate orderDate) {
        if (!gst.isActive()
                || orderDate.isBefore(gst.getEffectiveFrom())
                || (gst.getEffectiveTo() != null
                && orderDate.isAfter(gst.getEffectiveTo()))) {
            throw new ResourceConflictException(
                    "Product GST rate is not active for the order date"
            );
        }
    }

    private UUID requireUser(String userId) {
        UUID id;
        try {
            id = UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            throw new ResourceNotFoundException(
                    "Authenticated user not found"
            );
        }

        return appUserRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Authenticated user not found"
                        )
                )
                .getId();
    }

    private Customer requireActiveCustomer(UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Customer not found")
                );

        if (!customer.isActive()) {
            throw new ResourceConflictException(
                    "Customer is inactive"
            );
        }

        return customer;
    }

    private SalesOrder requireOrderForUpdate(UUID id) {
        return orderRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Sales order not found"
                        )
                );
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String costKey(UUID productId, UUID warehouseId) {
        return productId + ":" + warehouseId;
    }

    private SalesOrderResponse toResponse(SalesOrder order) {
        List<SalesOrderItem> orderItems =
                itemRepository.findBySalesOrderIdOrderByLineNumber(
                        order.getId()
                );

        List<UUID> itemIds = orderItems.stream()
                .map(SalesOrderItem::getId)
                .toList();

        Map<UUID, List<SalesOrderItemDispatchAllocation>> allocationsByItem =
                new HashMap<>();

        if (!itemIds.isEmpty()) {
            dispatchAllocationRepository
                    .findBySalesOrderItemIdInOrderBySalesOrderItemIdAscWarehouseCodeAsc(
                            itemIds
                    )
                    .forEach(allocation -> allocationsByItem
                            .computeIfAbsent(
                                    allocation.getSalesOrderItem().getId(),
                                    ignored -> new ArrayList<>()
                            )
                            .add(allocation));
        }

        List<SalesOrderItemResponse> items = orderItems.stream()
                .map(item -> new SalesOrderItemResponse(
                        item.getId(),
                        item.getProduct().getId(),
                        item.getSkuSnapshot(),
                        item.getProductNameSnapshot(),
                        item.getHsnCodeSnapshot(),
                        item.getUomCodeSnapshot(),
                        item.getLineNumber(),
                        item.getQuantity(),
                        item.getUnitSalePrice(),
                        item.getGstRate(),
                        item.getTaxableValue(),
                        item.getTaxAmount(),
                        item.getLineTotal(),
                        allocationsByItem.getOrDefault(
                                item.getId(),
                                List.of()
                        ).stream()
                                .map(allocation ->
                                        new SalesOrderWarehouseAllocationResponse(
                                                allocation.getId(),
                                                allocation.getWarehouse().getId(),
                                                allocation.getWarehouse().getCode(),
                                                allocation.getWarehouse().getName(),
                                                allocation.getDispatchedQuantity(),
                                                allocation.getUnitCostSnapshot(),
                                                allocation.getLineCostSnapshot()
                                        )
                                )
                                .toList()
                ))
                .toList();

        return new SalesOrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomer().getId(),
                order.getCustomer().getName(),
                order.getOrderDate(),
                order.getStatus(),
                order.getSubtotal(),
                order.getTaxTotal(),
                order.getGrandTotal(),
                order.getNotes(),
                order.getCreatedBy(),
                order.getCreatedAt(),
                order.getConfirmedAt(),
                order.getCancelledAt(),
                order.getCancellationReason(),
                items
        );
    }
}
