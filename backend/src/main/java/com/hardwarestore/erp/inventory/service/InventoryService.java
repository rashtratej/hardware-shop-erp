package com.hardwarestore.erp.inventory.service;

import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.repository.ProductRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.inventory.dto.*;
import com.hardwarestore.erp.inventory.entity.InventoryBalance;
import com.hardwarestore.erp.inventory.entity.OpeningCostInitialization;
import com.hardwarestore.erp.inventory.entity.StockMovement;
import com.hardwarestore.erp.inventory.repository.InventoryBalanceRepository;
import com.hardwarestore.erp.inventory.repository.InventoryProductRepository;
import com.hardwarestore.erp.inventory.repository.OpeningCostInitializationRepository;
import com.hardwarestore.erp.inventory.repository.StockMovementRepository;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.entity.WarehouseStock;
import com.hardwarestore.erp.warehouse.entity.WarehouseStockId;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseStockRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.UUID;



import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private final ProductRepository productRepository;
    private final InventoryBalanceRepository balanceRepository;
    private final StockMovementRepository movementRepository;
    private final AppUserRepository appUserRepository;
    private final WarehouseRepository warehouseRepository;
    private final WarehouseStockRepository warehouseStockRepository;
    private final InventoryProductRepository inventoryProductRepository;
    private final OpeningCostInitializationRepository openingCostRepository;

    public InventoryService(
            ProductRepository productRepository,
            InventoryBalanceRepository balanceRepository,
            StockMovementRepository movementRepository,
            AppUserRepository appUserRepository,
            WarehouseRepository warehouseRepository,
            WarehouseStockRepository warehouseStockRepository,
            InventoryProductRepository inventoryProductRepository,
            OpeningCostInitializationRepository openingCostRepository
    ) {
        this.productRepository = productRepository;
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
        this.appUserRepository = appUserRepository;
        this.warehouseRepository = warehouseRepository;
        this.warehouseStockRepository = warehouseStockRepository;
        this.inventoryProductRepository = inventoryProductRepository;
        this.openingCostRepository = openingCostRepository;
    }

    @Transactional
    public InventoryResponse stockIn(StockInRequest request, String userId) {
        return processMovement(
                request.productId(), request.quantity(), "IN",
                request.referenceType(), request.referenceId(),
                request.notes(), userId, null
        ).response();
    }

    @Transactional
    public InventoryResponse stockOut(StockOutRequest request, String userId) {
        return processMovement(
                request.productId(), request.quantity().negate(), "OUT",
                request.referenceType(), request.referenceId(),
                request.notes(), userId, null
        ).response();
    }

    @Transactional
    public BigDecimal stockOutWithCost(
            StockOutRequest request,
            String userId
    ) {
        MovementResult result = processMovement(
                request.productId(), request.quantity().negate(), "OUT",
                request.referenceType(), request.referenceId(),
                request.notes(), userId, null
        );

        if (result.unitCost() == null) {
            throw new ResourceConflictException(
                    "Unable to capture warehouse unit cost"
            );
        }

        return result.unitCost();
    }

    @Transactional
    public InventoryResponse adjust(
            StockAdjustmentRequest request,
            String userId
    ) {
        if (request.quantityChange().compareTo(BigDecimal.ZERO) == 0) {
            throw new ResourceConflictException(
                    "Adjustment quantity cannot be zero"
            );
        }

        return processMovement(
                request.productId(), request.quantityChange(), "ADJUSTMENT",
                request.referenceType(), request.referenceId(),
                request.notes(), userId, null
        ).response();
    }

    @Transactional
    public InventoryResponse receivePurchaseGoods(
            UUID productId,
            BigDecimal quantity,
            BigDecimal unitCost,
            UUID goodsReceiptId,
            String notes,
            String userId
    ) {
        return processMovement(
                productId, quantity, "IN",
                "GOODS_RECEIPT", goodsReceiptId,
                notes, userId, unitCost
        ).response();
    }

    @Transactional
    public InventoryResponse receiveSalesReturn(
            UUID productId,
            BigDecimal quantity,
            BigDecimal originalUnitCost,
            UUID salesReturnId,
            String notes,
            String userId
    ) {
        if (originalUnitCost == null || originalUnitCost.signum() < 0) {
            throw new ResourceConflictException(
                    "Original invoice unit cost must be provided and non-negative"
            );
        }

        return processMovement(
                productId,
                quantity,
                "IN",
                "SALES_RETURN",
                salesReturnId,
                notes,
                userId,
                originalUnitCost
        ).response();
    }

    @Transactional
    public void receivePurchaseGoodsAllocations(
            List<PurchaseGoodsAllocation> allocations,
            UUID goodsReceiptId,
            String notes,
            String userId
    ) {
        if (allocations == null || allocations.isEmpty()) {
            throw new ResourceConflictException(
                    "A goods receipt must contain at least one warehouse allocation"
            );
        }

        UUID createdBy;
        try {
            createdBy = UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            throw new ResourceConflictException(
                    "Authenticated user ID is invalid"
            );
        }

        appUserRepository.findById(createdBy)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"
                ));

        // Validate basic input before acquiring database locks.
        for (PurchaseGoodsAllocation allocation : allocations) {
            if (allocation == null
                    || allocation.productId() == null
                    || allocation.warehouseId() == null
                    || allocation.quantity() == null
                    || allocation.unitCost() == null) {
                throw new ResourceConflictException(
                        "Every receipt allocation must specify product, warehouse, quantity and unit cost"
                );
            }

            if (allocation.quantity().signum() <= 0) {
                throw new ResourceConflictException(
                        "Warehouse receipt quantities must be greater than zero"
                );
            }

            if (allocation.unitCost().signum() < 0) {
                throw new ResourceConflictException(
                        "Purchase unit cost cannot be negative"
                );
            }
        }

        List<UUID> warehouseIds = allocations.stream()
                .map(PurchaseGoodsAllocation::warehouseId)
                .distinct()
                .sorted()
                .toList();

        List<UUID> productIds = allocations.stream()
                .map(PurchaseGoodsAllocation::productId)
                .distinct()
                .sorted()
                .toList();

        // Global lock order: warehouses -> products -> balances -> stock.
        Map<UUID, Warehouse> warehouses = new java.util.LinkedHashMap<>();
        for (UUID warehouseId : warehouseIds) {
            Warehouse warehouse = warehouseRepository
                    .findByIdForUpdate(warehouseId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Warehouse not found: " + warehouseId
                    ));

            if (!warehouse.isActive()) {
                throw new ResourceConflictException(
                        "Warehouse " + warehouse.getCode()
                                + " is inactive. Activate it before receiving goods."
                );
            }

            warehouses.put(warehouseId, warehouse);
        }

        Map<UUID, Product> products = new java.util.LinkedHashMap<>();
        for (UUID productId : productIds) {
            Product product = productRepository
                    .findActiveByIdForUpdate(productId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Active product not found: " + productId
                    ));

            products.put(productId, product);
        }

        Map<UUID, InventoryBalance> balances = new java.util.LinkedHashMap<>();
        for (UUID productId : productIds) {
            Product product = products.get(productId);

            InventoryBalance balance = balanceRepository
                    .findByProductIdForUpdate(productId)
                    .orElseGet(() -> balanceRepository.save(
                            InventoryBalance.create(product)
                    ));

            balances.put(productId, balance);
        }

        // Normalize quantities against each product's UOM and aggregate
        // quantities by product before changing global inventory.
        Map<UUID, BigDecimal> totalsByProduct = new java.util.LinkedHashMap<>();
        for (PurchaseGoodsAllocation allocation : allocations) {
            Product product = products.get(allocation.productId());
            BigDecimal normalized;

            try {
                normalized = allocation.quantity().setScale(
                        product.getUom().getQuantityScale(),
                        RoundingMode.UNNECESSARY
                );
            } catch (ArithmeticException exception) {
                throw new ResourceConflictException(
                        "Quantity for product " + product.getSku()
                                + " exceeds the precision allowed for "
                                + product.getUom().getCode()
                );
            }

            if (normalized.signum() <= 0) {
                throw new ResourceConflictException(
                        "Receipt allocation quantity must be greater than zero for "
                                + product.getSku()
                );
            }

            totalsByProduct.merge(
                    product.getId(),
                    normalized,
                    BigDecimal::add
            );
        }

        // Lock all warehouse stock rows in a deterministic order.
        Map<WarehouseStockId, WarehouseStock> stocks =
                new java.util.LinkedHashMap<>();

        List<WarehouseStockId> stockIds = allocations.stream()
                .map(allocation -> new WarehouseStockId(
                        allocation.warehouseId(),
                        allocation.productId()
                ))
                .distinct()
                .sorted(
                        java.util.Comparator
                                .comparing(WarehouseStockId::getWarehouseId)
                                .thenComparing(WarehouseStockId::getProductId)
                )
                .toList();

        for (WarehouseStockId stockId : stockIds) {
            Warehouse warehouse = warehouses.get(stockId.getWarehouseId());
            Product product = products.get(stockId.getProductId());

            WarehouseStock stock = warehouseStockRepository
                    .findByIdForUpdate(stockId)
                    .orElseGet(() -> warehouseStockRepository.save(
                            WarehouseStock.create(warehouse, product)
                    ));

            stocks.put(stockId, stock);
        }

        // Apply each warehouse receipt using its own weighted-average cost.
        for (PurchaseGoodsAllocation allocation : allocations) {
            WarehouseStockId stockId = new WarehouseStockId(
                    allocation.warehouseId(),
                    allocation.productId()
            );

            Product product = products.get(allocation.productId());
            Warehouse warehouse = warehouses.get(allocation.warehouseId());
            WarehouseStock stock = stocks.get(stockId);

            BigDecimal quantity = allocation.quantity().setScale(
                    product.getUom().getQuantityScale(),
                    RoundingMode.UNNECESSARY
            );

            BigDecimal unitCost = allocation.unitCost().setScale(
                    4, RoundingMode.HALF_UP
            );

            try {
                stock.receive(quantity, unitCost);
            } catch (IllegalArgumentException | IllegalStateException exception) {
                throw new ResourceConflictException(
                        "Unable to receive " + product.getSku()
                                + " into warehouse " + warehouse.getCode()
                                + ": " + exception.getMessage()
                );
            }

            movementRepository.save(StockMovement.create(
                    product,
                    warehouse,
                    "IN",
                    quantity,
                    "GOODS_RECEIPT",
                    goodsReceiptId,
                    notes,
                    createdBy,
                    unitCost
            ));
        }

        // Global inventory is updated once per product, regardless of
        // how many warehouses received that product.
        for (UUID productId : productIds) {
            try {
                balances.get(productId).applyChange(
                        totalsByProduct.get(productId)
                );
            } catch (IllegalArgumentException | IllegalStateException exception) {
                throw new ResourceConflictException(
                        "Unable to update global inventory for product "
                                + products.get(productId).getSku()
                                + ": " + exception.getMessage()
                );
            }
        }

        warehouseStockRepository.flush();
        balanceRepository.flush();
        movementRepository.flush();
    }

    @Transactional
    public List<SupplierReturnCost> dispatchSupplierReturnAllocations(
            List<SupplierReturnAllocation> allocations,
            UUID supplierReturnId,
            String notes,
            String userId
    ) {
        if (allocations == null || allocations.isEmpty()) {
            throw new ResourceConflictException(
                    "A supplier return must contain at least one warehouse allocation"
            );
        }

        if (supplierReturnId == null) {
            throw new ResourceConflictException("Supplier return ID is required");
        }

        UUID createdBy;
        try {
            createdBy = UUID.fromString(userId);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ResourceConflictException("Authenticated user ID is invalid");
        }

        appUserRepository.findById(createdBy)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"
                ));

        java.util.Set<String> allocationKeys = new java.util.HashSet<>();

        for (SupplierReturnAllocation allocation : allocations) {
            if (allocation == null
                    || allocation.productId() == null
                    || allocation.warehouseId() == null
                    || allocation.quantity() == null) {
                throw new ResourceConflictException(
                        "Every supplier return allocation must specify product, warehouse and quantity"
                );
            }

            if (allocation.quantity().signum() <= 0) {
                throw new ResourceConflictException(
                        "Supplier return quantities must be greater than zero"
                );
            }

            String key = allocation.productId() + ":" + allocation.warehouseId();

            if (!allocationKeys.add(key)) {
                throw new ResourceConflictException(
                        "A product cannot have duplicate allocations to the same warehouse in one supplier return"
                );
            }
        }

        List<UUID> warehouseIds = allocations.stream()
                .map(SupplierReturnAllocation::warehouseId)
                .distinct()
                .sorted()
                .toList();

        List<UUID> productIds = allocations.stream()
                .map(SupplierReturnAllocation::productId)
                .distinct()
                .sorted()
                .toList();

        Map<UUID, Warehouse> warehouses = new java.util.LinkedHashMap<>();

        for (UUID warehouseId : warehouseIds) {
            Warehouse warehouse = warehouseRepository.findByIdForUpdate(warehouseId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Warehouse not found: " + warehouseId
                    ));

            if (!warehouse.isActive()) {
                throw new ResourceConflictException(
                        "Warehouse " + warehouse.getCode()
                                + " is inactive. Activate it before processing supplier returns."
                );
            }

            warehouses.put(warehouseId, warehouse);
        }

        Map<UUID, Product> products = new java.util.LinkedHashMap<>();

        for (UUID productId : productIds) {
            Product product = productRepository.findActiveByIdForUpdate(productId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Active product not found: " + productId
                    ));

            products.put(productId, product);
        }

        Map<UUID, BigDecimal> totalsByProduct = new java.util.LinkedHashMap<>();

        for (SupplierReturnAllocation allocation : allocations) {
            Product product = products.get(allocation.productId());

            BigDecimal quantity;

            try {
                quantity = allocation.quantity().setScale(
                        product.getUom().getQuantityScale(),
                        RoundingMode.UNNECESSARY
                );
            } catch (ArithmeticException exception) {
                throw new ResourceConflictException(
                        "Return quantity for " + product.getSku()
                                + " exceeds the precision allowed for "
                                + product.getUom().getCode()
                );
            }

            if (quantity.signum() <= 0) {
                throw new ResourceConflictException(
                        "Return quantity must be greater than zero for "
                                + product.getSku()
                );
            }

            totalsByProduct.merge(
                    product.getId(),
                    quantity,
                    BigDecimal::add
            );
        }

        Map<UUID, InventoryBalance> balances = new java.util.LinkedHashMap<>();

        for (UUID productId : productIds) {
            InventoryBalance balance = balanceRepository.findByProductIdForUpdate(productId)
                    .orElseThrow(() -> new ResourceConflictException(
                            "Inventory balance is missing for product "
                                    + products.get(productId).getSku()
                    ));

            balances.put(productId, balance);
        }

        List<WarehouseStockId> stockIds = allocations.stream()
                .map(allocation -> new WarehouseStockId(
                        allocation.warehouseId(),
                        allocation.productId()
                ))
                .distinct()
                .sorted(
                        java.util.Comparator
                                .comparing(WarehouseStockId::getWarehouseId)
                                .thenComparing(WarehouseStockId::getProductId)
                )
                .toList();

        Map<WarehouseStockId, WarehouseStock> stocks =
                new java.util.LinkedHashMap<>();

        for (WarehouseStockId stockId : stockIds) {
            WarehouseStock stock = warehouseStockRepository.findByIdForUpdate(stockId)
                    .orElseThrow(() -> new ResourceConflictException(
                            "No stock record exists for product "
                                    + products.get(stockId.getProductId()).getSku()
                                    + " in warehouse "
                                    + warehouses.get(stockId.getWarehouseId()).getCode()
                    ));

            if (!stock.isCostInitialized()) {
                throw new ResourceConflictException(
                        "Warehouse stock cost is not initialized for product "
                                + products.get(stockId.getProductId()).getSku()
                                + " in warehouse "
                                + warehouses.get(stockId.getWarehouseId()).getCode()
                );
            }

            stocks.put(stockId, stock);
        }

        // Protect stock reserved in MAIN before processing supplier returns.
        for (UUID productId : productIds) {
            BigDecimal mainReturn = allocations.stream()
                    .filter(a -> a.productId().equals(productId))
                    .filter(a -> "MAIN".equals(
                            warehouses.get(a.warehouseId()).getCode()
                    ))
                    .map(a -> a.quantity().setScale(
                            products.get(productId).getUom().getQuantityScale(),
                            RoundingMode.UNNECESSARY
                    ))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (mainReturn.signum() > 0) {
                Warehouse main = warehouses.values().stream()
                        .filter(w -> "MAIN".equals(w.getCode()))
                        .findFirst()
                        .orElseThrow();

                WarehouseStock mainStock = stocks.get(
                        new WarehouseStockId(main.getId(), productId)
                );

                if (mainStock.getQuantityOnHand()
                        .subtract(mainReturn)
                        .compareTo(balances.get(productId).getQuantityReserved()) < 0) {
                    throw new ResourceConflictException(
                            "Supplier return from MAIN would reduce "
                                    + products.get(productId).getSku()
                                    + " below its reserved quantity. Move the reservation "
                                    + "or dispatch stock from another warehouse."
                    );
                }
            }
        }

        List<SupplierReturnCost> results = new java.util.ArrayList<>();

        for (SupplierReturnAllocation allocation : allocations) {
            Product product = products.get(allocation.productId());
            Warehouse warehouse = warehouses.get(allocation.warehouseId());

            WarehouseStock stock = stocks.get(new WarehouseStockId(
                    allocation.warehouseId(),
                    allocation.productId()
            ));

            BigDecimal quantity = allocation.quantity().setScale(
                    product.getUom().getQuantityScale(),
                    RoundingMode.UNNECESSARY
            );

            BigDecimal unitCost;

            try {
                unitCost = stock.issue(quantity);
            } catch (IllegalArgumentException | IllegalStateException exception) {
                throw new ResourceConflictException(
                        "Unable to return " + product.getSku()
                                + " from warehouse " + warehouse.getCode()
                                + ": " + exception.getMessage()
                );
            }

            BigDecimal lineCost = quantity.multiply(unitCost)
                    .setScale(4, RoundingMode.HALF_UP);

            movementRepository.save(StockMovement.create(
                    product,
                    warehouse,
                    "OUT",
                    quantity.negate(),
                    "SUPPLIER_RETURN",
                    supplierReturnId,
                    notes,
                    createdBy,
                    unitCost
            ));

            results.add(new SupplierReturnCost(
                    product.getId(),
                    warehouse.getId(),
                    quantity,
                    unitCost,
                    lineCost
            ));
        }

        for (UUID productId : productIds) {
            try {
                balances.get(productId).applyChange(
                        totalsByProduct.get(productId).negate()
                );
            } catch (IllegalArgumentException | IllegalStateException exception) {
                throw new ResourceConflictException(
                        "Unable to update global inventory for "
                                + products.get(productId).getSku()
                                + ": " + exception.getMessage()
                );
            }
        }

        warehouseStockRepository.flush();
        balanceRepository.flush();
        movementRepository.flush();

        return results;
    }


    private MovementResult processMovement(
            UUID productId,
            BigDecimal change,
            String movementType,
            String referenceType,
            UUID referenceId,
            String notes,
            String userId,
            BigDecimal incomingUnitCost
    ) {
        // Match stock-transfer and batch-receipt lock order.
        Warehouse mainWarehouse = warehouseRepository
                .findByCodeAndActiveTrue("MAIN")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active MAIN warehouse not found"
                ));

        Warehouse warehouse = warehouseRepository
                .findByIdForUpdate(mainWarehouse.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "MAIN warehouse not found"
                ));

        if (!warehouse.isActive()) {
            throw new ResourceConflictException(
                    "The MAIN warehouse is inactive. Activate it before changing stock."
            );
        }

        Product product = productRepository
                .findActiveByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active product not found: " + productId
                ));

        try {
            change = change.setScale(
                    product.getUom().getQuantityScale(),
                    RoundingMode.UNNECESSARY
            );
        } catch (ArithmeticException exception) {
            throw new ResourceConflictException(
                    "Quantity exceeds the precision allowed for this unit"
            );
        }

        if (change.signum() == 0) {
            throw new ResourceConflictException("Quantity cannot be zero");
        }

        InventoryBalance balance = balanceRepository
                .findByProductIdForUpdate(productId)
                .orElseGet(() -> balanceRepository.save(
                        InventoryBalance.create(product)
                ));

        WarehouseStockId stockId = new WarehouseStockId(
                warehouse.getId(), productId
        );

        WarehouseStock warehouseStock = warehouseStockRepository
                .findByIdForUpdate(stockId)
                .orElseGet(() -> warehouseStockRepository.save(
                        WarehouseStock.create(warehouse, product)
                ));

        BigDecimal unitCost = null;

        try {
            if (change.signum() > 0) {
                if (("GOODS_RECEIPT".equals(referenceType)
                        || "SALES_RETURN".equals(referenceType))
                        && incomingUnitCost != null) {
                    warehouseStock.receive(change, incomingUnitCost);
                } else {
                    warehouseStock.addUncosted(change);
                }
            } else {
                unitCost = warehouseStock.issue(change.abs());
            }

            balance.applyChange(change);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw new ResourceConflictException(exception.getMessage());
        }

        UUID createdBy = appUserRepository
                .findById(UUID.fromString(userId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"
                ))
                .getId();

        movementRepository.save(StockMovement.create(
                product, warehouse, movementType, change,
                referenceType, referenceId, notes, createdBy,
                incomingUnitCost != null ? incomingUnitCost : unitCost
        ));

        warehouseStockRepository.flush();
        balanceRepository.flush();
        movementRepository.flush();

        return new MovementResult(toInventoryResponse(balance), unitCost);
    }

    @Transactional(readOnly = true)
    public InventoryResponse getInventory(UUID productId) {
        InventoryBalance balance = balanceRepository
                .findByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Inventory not found for product: " + productId
                ));

        return toInventoryResponse(balance);
    }

    @Transactional(readOnly = true)
    public Page<StockMovementResponse> getMovements(
            UUID productId,
            Pageable pageable
    ) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found");
        }

        return movementRepository
                .findByProductIdOrderByCreatedAtDesc(productId, pageable)
                .map(this::toMovementResponse);
    }

    @Transactional(readOnly = true)
    public Page<InventoryResponse> getInventoryPage(
            String search,
            boolean lowStock,
            Pageable pageable
    ) {
        String normalizedSearch =
                search == null || search.isBlank()
                        ? ""
                        : search.trim();

        Page<Product> productPage =
                inventoryProductRepository.findInventoryProducts(
                        normalizedSearch,
                        lowStock,
                        pageable
                );

        List<UUID> productIds = productPage.getContent()
                .stream()
                .map(Product::getId)
                .toList();

        Map<UUID, InventoryBalance> balances =
                balanceRepository.findAllByProduct_IdIn(productIds)
                        .stream()
                        .collect(Collectors.toMap(
                                balance -> balance.getProduct().getId(),
                                balance -> balance
                        ));

        return productPage.map(product ->
                toInventoryResponse(
                        product,
                        balances.get(product.getId())
                )
        );
    }
    @Transactional
    public List<SalesDispatchCost> dispatchSalesOrderAllocations(
            List<SalesDispatchAllocation> allocations,
            UUID salesOrderId,
            String notes,
            String userId
    ) {
        if (allocations == null || allocations.isEmpty()) {
            throw new ResourceConflictException(
                    "A sales order must contain at least one warehouse dispatch allocation"
            );
        }

        UUID createdBy;
        try {
            createdBy = UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            throw new ResourceConflictException("Authenticated user ID is invalid");
        }

        appUserRepository.findById(createdBy)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"
                ));

        java.util.Set<String> allocationKeys = new java.util.HashSet<>();
        for (SalesDispatchAllocation allocation : allocations) {
            if (allocation == null
                    || allocation.productId() == null
                    || allocation.warehouseId() == null
                    || allocation.quantity() == null) {
                throw new ResourceConflictException(
                        "Every sales dispatch allocation must specify product, warehouse and quantity"
                );
            }

            if (allocation.quantity().signum() <= 0) {
                throw new ResourceConflictException(
                        "Sales dispatch quantities must be greater than zero"
                );
            }

            String key = allocation.productId() + ":" + allocation.warehouseId();
            if (!allocationKeys.add(key)) {
                throw new ResourceConflictException(
                        "A product cannot have duplicate allocations to the same warehouse in one dispatch"
                );
            }
        }

        List<UUID> warehouseIds = allocations.stream()
                .map(SalesDispatchAllocation::warehouseId)
                .distinct()
                .sorted()
                .toList();

        List<UUID> productIds = allocations.stream()
                .map(SalesDispatchAllocation::productId)
                .distinct()
                .sorted()
                .toList();

        // Shared lock order: warehouses -> products -> balances -> stock.
        Map<UUID, Warehouse> warehouses = new java.util.LinkedHashMap<>();
        for (UUID warehouseId : warehouseIds) {
            Warehouse warehouse = warehouseRepository.findByIdForUpdate(warehouseId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Warehouse not found: " + warehouseId
                    ));

            if (!warehouse.isActive()) {
                throw new ResourceConflictException(
                        "Warehouse " + warehouse.getCode()
                                + " is inactive. Activate it before dispatching sales."
                );
            }

            warehouses.put(warehouseId, warehouse);
        }

        Map<UUID, Product> products = new java.util.LinkedHashMap<>();
        for (UUID productId : productIds) {
            Product product = productRepository.findActiveByIdForUpdate(productId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Active product not found: " + productId
                    ));
            products.put(productId, product);
        }

        Map<UUID, BigDecimal> totalsByProduct = new java.util.LinkedHashMap<>();
        for (SalesDispatchAllocation allocation : allocations) {
            Product product = products.get(allocation.productId());
            BigDecimal quantity;

            try {
                quantity = allocation.quantity().setScale(
                        product.getUom().getQuantityScale(),
                        RoundingMode.UNNECESSARY
                );
            } catch (ArithmeticException exception) {
                throw new ResourceConflictException(
                        "Dispatch quantity for " + product.getSku()
                                + " exceeds the precision allowed for "
                                + product.getUom().getCode()
                );
            }

            if (quantity.signum() <= 0) {
                throw new ResourceConflictException(
                        "Dispatch quantity must be greater than zero for " + product.getSku()
                );
            }

            totalsByProduct.merge(product.getId(), quantity, BigDecimal::add);
        }

        Map<UUID, InventoryBalance> balances = new java.util.LinkedHashMap<>();
        for (UUID productId : productIds) {
            InventoryBalance balance = balanceRepository.findByProductIdForUpdate(productId)
                    .orElseThrow(() -> new ResourceConflictException(
                            "Inventory balance is missing for product "
                                    + products.get(productId).getSku()
                    ));
            balances.put(productId, balance);
        }

        List<WarehouseStockId> stockIds = allocations.stream()
                .map(allocation -> new WarehouseStockId(
                        allocation.warehouseId(),
                        allocation.productId()
                ))
                .distinct()
                .sorted(
                        java.util.Comparator
                                .comparing(WarehouseStockId::getWarehouseId)
                                .thenComparing(WarehouseStockId::getProductId)
                )
                .toList();

        Map<WarehouseStockId, WarehouseStock> stocks = new java.util.LinkedHashMap<>();
        for (WarehouseStockId stockId : stockIds) {
            WarehouseStock stock = warehouseStockRepository.findByIdForUpdate(stockId)
                    .orElseThrow(() -> new ResourceConflictException(
                            "No stock record exists for product "
                                    + products.get(stockId.getProductId()).getSku()
                                    + " in warehouse "
                                    + warehouses.get(stockId.getWarehouseId()).getCode()
                    ));
            stocks.put(stockId, stock);
        }

        // Check all MAIN allocations together before changing any stock.
        for (UUID productId : productIds) {
            BigDecimal mainDispatch = allocations.stream()
                    .filter(a -> a.productId().equals(productId))
                    .filter(a -> "MAIN".equals(
                            warehouses.get(a.warehouseId()).getCode()
                    ))
                    .map(SalesDispatchAllocation::quantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (mainDispatch.signum() > 0) {
                Warehouse main = warehouses.values().stream()
                        .filter(w -> "MAIN".equals(w.getCode()))
                        .findFirst()
                        .orElseThrow();

                WarehouseStock mainStock = stocks.get(
                        new WarehouseStockId(main.getId(), productId)
                );

                if (mainStock.getQuantityOnHand().subtract(mainDispatch)
                        .compareTo(balances.get(productId).getQuantityReserved()) < 0) {
                    throw new ResourceConflictException(
                            "Dispatch from MAIN would reduce " + products.get(productId).getSku()
                                    + " below its reserved quantity. Dispatch from another warehouse "
                                    + "or reduce the reserved orders first."
                    );
                }
            }
        }

        List<SalesDispatchCost> results = new java.util.ArrayList<>();

        for (SalesDispatchAllocation allocation : allocations) {
            Product product = products.get(allocation.productId());
            Warehouse warehouse = warehouses.get(allocation.warehouseId());
            WarehouseStock stock = stocks.get(new WarehouseStockId(
                    allocation.warehouseId(),
                    allocation.productId()
            ));

            BigDecimal quantity = allocation.quantity().setScale(
                    product.getUom().getQuantityScale(),
                    RoundingMode.UNNECESSARY
            );

            BigDecimal unitCost;
            try {
                unitCost = stock.issue(quantity);
            } catch (IllegalArgumentException | IllegalStateException exception) {
                throw new ResourceConflictException(
                        "Unable to dispatch " + product.getSku()
                                + " from warehouse " + warehouse.getCode()
                                + ": " + exception.getMessage()
                );
            }

            BigDecimal lineCost = quantity.multiply(unitCost)
                    .setScale(4, RoundingMode.HALF_UP);

            movementRepository.save(StockMovement.create(
                    product,
                    warehouse,
                    "OUT",
                    quantity.negate(),
                    "SALES_ORDER",
                    salesOrderId,
                    notes,
                    createdBy,
                    unitCost
            ));

            results.add(new SalesDispatchCost(
                    product.getId(),
                    warehouse.getId(),
                    quantity,
                    unitCost,
                    lineCost
            ));
        }

        for (UUID productId : productIds) {
            try {
                balances.get(productId).applyChange(
                        totalsByProduct.get(productId).negate()
                );
            } catch (IllegalArgumentException | IllegalStateException exception) {
                throw new ResourceConflictException(
                        "Unable to update global inventory for "
                                + products.get(productId).getSku()
                                + ": " + exception.getMessage()
                );
            }
        }

        warehouseStockRepository.flush();
        balanceRepository.flush();
        movementRepository.flush();

        return results;
    }

    @Transactional
    public OpeningCostInitializationResponse initializeOpeningCost(
            OpeningCostInitializationRequest request,
            String userId
    ) {
        // Keep the global lock order consistent with receipts, transfers
        // and sales dispatch: warehouse before product.
        Warehouse warehouse = warehouseRepository
                .findByCodeAndActiveTrue("MAIN")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active MAIN warehouse not found"
                ));

        warehouse = warehouseRepository.findByIdForUpdate(warehouse.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "MAIN warehouse not found"
                ));

        if (!warehouse.isActive()) {
            throw new ResourceConflictException(
                    "MAIN warehouse is inactive. Activate it before initializing stock cost."
            );
        }

        Product product = productRepository
                .findActiveByIdForUpdate(request.productId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active product not found: " + request.productId()
                ));

        WarehouseStockId stockId = new WarehouseStockId(
                warehouse.getId(),
                product.getId()
        );

        WarehouseStock stock = warehouseStockRepository
                .findByIdForUpdate(stockId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Warehouse stock not found for product"
                ));

        if (stock.isCostInitialized()) {
            throw new ResourceConflictException(
                    "Stock cost is already initialized for this product"
            );
        }

        if (stock.getQuantityOnHand().signum() <= 0) {
            throw new ResourceConflictException(
                    "Cannot initialize opening cost for zero stock"
            );
        }

        UUID adminId;
        try {
            adminId = UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            throw new ResourceConflictException(
                    "Authenticated user ID is invalid"
            );
        }

        appUserRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"
                ));

        BigDecimal quantity = stock.getQuantityOnHand();
        BigDecimal unitCost = request.unitCost().setScale(
                4, RoundingMode.HALF_UP
        );

        try {
            stock.initializeOpeningCost(unitCost);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw new ResourceConflictException(exception.getMessage());
        }

        OpeningCostInitialization audit =
                openingCostRepository.save(
                        OpeningCostInitialization.create(
                                warehouse,
                                product,
                                quantity,
                                unitCost,
                                request.notes(),
                                adminId
                        )
                );

        warehouseStockRepository.flush();
        openingCostRepository.flush();

        return new OpeningCostInitializationResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                warehouse.getCode(),
                quantity,
                unitCost,
                quantity.multiply(unitCost)
                        .setScale(4, RoundingMode.HALF_UP),
                request.notes().trim(),
                audit.getId()
        );
    }

    private InventoryResponse toInventoryResponse(InventoryBalance balance) {
        Product product = balance.getProduct();
        BigDecimal available = balance.getQuantityOnHand()
                .subtract(balance.getQuantityReserved());

        return new InventoryResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getUom().getCode(),
                balance.getQuantityOnHand(),
                balance.getQuantityReserved(),
                available,
                product.getReorderLevel(),
                available.compareTo(product.getReorderLevel()) <= 0,
                balance.getUpdatedAt()
        );
    }

    private StockMovementResponse toMovementResponse(StockMovement movement) {
        return new StockMovementResponse(
                movement.getId(),
                movement.getProduct().getId(),
                movement.getProduct().getSku(),
                movement.getWarehouse() == null ? null : movement.getWarehouse().getId(),
                movement.getWarehouse() == null ? null : movement.getWarehouse().getCode(),
                movement.getMovementType(),
                movement.getQuantityChange(),
                movement.getUnitCost(),
                movement.getReferenceType(),
                movement.getReferenceId(),
                movement.getNotes(),
                movement.getCreatedBy(),
                movement.getCreatedAt()
        );
    }

    private record MovementResult(
            InventoryResponse response,
            BigDecimal unitCost
    ) {}

    private InventoryResponse toInventoryResponse(
            Product product,
            InventoryBalance balance
    ) {
        BigDecimal quantityOnHand = balance == null
                ? BigDecimal.ZERO
                : balance.getQuantityOnHand();

        BigDecimal quantityReserved = balance == null
                ? BigDecimal.ZERO
                : balance.getQuantityReserved();

        BigDecimal availableQuantity =
                quantityOnHand.subtract(quantityReserved);

        BigDecimal reorderLevel = product.getReorderLevel();

        return new InventoryResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getUom().getCode(),
                quantityOnHand,
                quantityReserved,
                availableQuantity,
                reorderLevel,
                availableQuantity.compareTo(reorderLevel) <= 0,
                balance == null ? null : balance.getUpdatedAt()
        );
    }
}
