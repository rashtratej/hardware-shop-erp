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
                .findByProductId(productId)
                .orElseGet(() -> balanceRepository.save(
                        InventoryBalance.create(product)
                ));

        Warehouse warehouse = warehouseRepository
                .findByCodeAndActiveTrue("MAIN")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active MAIN warehouse not found"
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
                product, movementType, change,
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
    public OpeningCostInitializationResponse initializeOpeningCost(
            OpeningCostInitializationRequest request,
            String userId
    ) {
        Product product = productRepository
                .findActiveByIdForUpdate(request.productId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active product not found: " + request.productId()
                ));

        Warehouse warehouse = warehouseRepository
                .findByCodeAndActiveTrue("MAIN")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active MAIN warehouse not found"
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
                movement.getMovementType(),
                movement.getQuantityChange(),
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
