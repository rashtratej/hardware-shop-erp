package com.hardwarestore.erp.sales.service;

import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.GstRate;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.repository.ProductRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.customer.repository.CustomerRepository;
import com.hardwarestore.erp.inventory.dto.StockOutRequest;
import com.hardwarestore.erp.inventory.service.InventoryService;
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

    public SalesOrderService(
            SalesOrderRepository orderRepository,
            SalesOrderItemRepository itemRepository,
            CustomerRepository customerRepository,
            ProductRepository productRepository,
            AppUserRepository appUserRepository,
            InventoryService inventoryService
    ) {
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.appUserRepository = appUserRepository;
        this.inventoryService = inventoryService;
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

        List<SalesOrderItem> orderedItems = new ArrayList<>(items);
        orderedItems.sort(Comparator.comparing(
                item -> item.getProduct().getId()
        ));

        for (SalesOrderItem item : orderedItems) {
            BigDecimal unitCost = inventoryService.stockOutWithCost(
                    new StockOutRequest(
                            item.getProduct().getId(),
                            item.getQuantity(),
                            "SALES_ORDER",
                            order.getId(),
                            "Sales order " + order.getOrderNumber()
                    ),
                    userId
            );

            item.captureUnitCost(unitCost);
        }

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

            subtotal = subtotal.add(taxableValue);
            taxTotal = taxTotal.add(taxAmount);
        }

        itemRepository.saveAll(items);

        order.updateTotals(
                subtotal.setScale(2, RoundingMode.HALF_UP),
                taxTotal.setScale(2, RoundingMode.HALF_UP),
                subtotal.add(taxTotal).setScale(2, RoundingMode.HALF_UP)
        );

        orderRepository.flush();
        itemRepository.flush();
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

    private SalesOrderResponse toResponse(SalesOrder order) {
        List<SalesOrderItemResponse> items =
                itemRepository.findBySalesOrderIdOrderByLineNumber(
                        order.getId()
                ).stream()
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
                                item.getLineTotal()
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
